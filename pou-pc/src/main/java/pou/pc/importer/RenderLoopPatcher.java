package pou.pc.importer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.Map;

/**
 * Version-independent ASM bytecode patcher that upgrades Pou's render loop thread
 * ({@code Thread.run()} invoking {@code SurfaceHolder.unlockCanvasAndPost} +
 * {@code SystemClock.elapsedRealtime()}) from 1 ms integer granularity to nanosecond
 * precision ({@code SystemClock.elapsedNanos()}) while preserving the exact 16.000 ms
 * (62.5 Hz) physics/logic timestep.
 *
 * <p>Eliminates 1 ms interpolation staircases (which cause 6–25% velocity jitter at
 * 120/144/165/240 Hz) and clamps sub-frame interpolation cleanly to {@code [0.0f, 1.0f]}.</p>
 */
public final class RenderLoopPatcher {

    private RenderLoopPatcher() {
    }

    /**
     * Scans translated JVM class bytes and patches Pou's render loop thread in place.
     *
     * @return number of render loop classes patched (expected {@code 1})
     */
    public static int patchRenderLoopClasses(Map<String, byte[]> classBytes) {
        int patchedCount = 0;
        for (Map.Entry<String, byte[]> entry : classBytes.entrySet()) {
            byte[] raw = entry.getValue();
            if (isPouRenderLoopClass(raw)) {
                byte[] patched = patchRenderLoop(raw);
                entry.setValue(patched);
                patchedCount++;
            } else if ("om3".equals(entry.getKey())) {
                // Fix Pou's widescreen bug in Star Popper (om3.D()): it set wheel center g1 = v54.d
                // (half screen width) instead of d1 / 2.0f (half board width), shifting the star wheel
                // far right of the shooter in 16:9 / 21:9!
                entry.setValue(patchStarPopperWidescreenCenter(raw));
            }
        }
        return patchedCount;
    }

    private static byte[] patchStarPopperWidescreenCenter(byte[] classBytes) {
        ClassReader cr = new ClassReader(classBytes);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if (!"D".equals(name) || !"()V".equals(desc)) {
                    return mv;
                }
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            // this.g1 = this.d1 / 2.0f;
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitFieldInsn(Opcodes.GETFIELD, "om3", "d1", "F");
                            super.visitInsn(Opcodes.FCONST_2);
                            super.visitInsn(Opcodes.FDIV);
                            super.visitFieldInsn(Opcodes.PUTFIELD, "om3", "g1", "F");
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }

    private static boolean isPouRenderLoopClass(byte[] classBytes) {
        final boolean[] isThread = { false };
        final boolean[] hasUnlockPost = { false };
        final boolean[] hasElapsedRealtime = { false };
        final boolean[] hasTickConst = { false };

        ClassReader cr = new ClassReader(classBytes);
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String sig, String superName, String[] ifaces) {
                isThread[0] = "java/lang/Thread".equals(superName);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                if (!isThread[0] || !"run".equals(name) || !"()V".equals(desc)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isIface) {
                        if ("android/view/SurfaceHolder".equals(owner)
                                && "unlockCanvasAndPost".equals(mName)
                                && "(Landroid/graphics/Canvas;)V".equals(mDesc)) {
                            hasUnlockPost[0] = true;
                        } else if ("android/os/SystemClock".equals(owner)
                                && "elapsedRealtime".equals(mName)
                                && "()J".equals(mDesc)) {
                            hasElapsedRealtime[0] = true;
                        }
                    }

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (Long.valueOf(16L).equals(value)) {
                            hasTickConst[0] = true;
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

        return isThread[0] && hasUnlockPost[0] && hasElapsedRealtime[0] && hasTickConst[0];
    }

    private static byte[] patchRenderLoop(byte[] classBytes) {
        ClassReader cr = new ClassReader(classBytes);
        // Zero stack/frame shape changes: we only swap constant operands & static call targets.
        ClassWriter cw = new ClassWriter(cr, 0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if (!"run".equals(name) || !"()V".equals(desc)) {
                    return mv;
                }
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isIface) {
                        if (opcode == Opcodes.INVOKESTATIC
                                && "android/os/SystemClock".equals(owner)
                                && "elapsedRealtime".equals(mName)
                                && "()J".equals(mDesc)) {
                            super.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "android/os/SystemClock",
                                    "elapsedNanos",
                                    "()J",
                                    false);
                            return;
                        }
                        if (opcode == Opcodes.INVOKESTATIC
                                && "me/pou/app/view/AppView".equals(owner)
                                && "(Landroid/graphics/Canvas;F)V".equals(mDesc)) {
                            // Clamp float interp on top of stack to [0.0f, 1.0f] cleanly (float -> float, 0 net stack delta)
                            super.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "pou/pc/runtime/HighFpsClockHook",
                                    "clampInterp",
                                    "(F)F",
                                    false);
                            super.visitMethodInsn(opcode, owner, mName, mDesc, isIface);
                            return;
                        }
                        if (opcode == Opcodes.INVOKEVIRTUAL
                                && "me/pou/app/view/AppView".equals(owner)
                                && "(D)V".equals(mDesc)) {
                            // Record logic tick for TPS telemetry without changing stack
                            super.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    "pou/pc/runtime/HighFpsClockHook",
                                    "onLogicTick",
                                    "(D)D",
                                    false);
                            super.visitMethodInsn(opcode, owner, mName, mDesc, isIface);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mName, mDesc, isIface);
                    }

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (Long.valueOf(16L).equals(value)) {
                            super.visitLdcInsn(16_000_000L);
                        } else if (Double.valueOf(1000.0d).equals(value)) {
                            super.visitLdcInsn(1_000_000_000.0d);
                        } else if (Float.valueOf(16.0f).equals(value)) {
                            super.visitLdcInsn(16_000_000.0f);
                        } else {
                            super.visitLdcInsn(value);
                        }
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
}
