package pou.pc.importer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Map;

/**
 * Version-independent ASM bytecode patcher improving native Widescreen (16:9 & 21:9) parity:
 * <ol>
 *   <li>Clamps {@code AppView.q} at {@code 2.40f} inside {@code AppView.b(int, int)} so 21:9 / 32:9
 *       ultrawide aspect ratios preserve 1.0x minigame physics speeds.</li>
 *   <li>Clamps Tumble's {@code AppView.m * -13.0f} Box2D gravity ratio to {@code >= 1.5f}
 *       so Tumble never gets weak moon gravity in landscape/widescreen.</li>
 * </ol>
 */
public final class WidescreenPatcher {

    private static final String APPVIEW_INTERNAL = "me/pou/app/view/AppView";
    private static final String HOOK_INTERNAL = "pou/pc/runtime/WidescreenHook";

    private WidescreenPatcher() {
    }

    public static int patchWidescreenClasses(Map<String, byte[]> classBytes) {
        int patched = 0;

        byte[] appViewBytes = classBytes.get(APPVIEW_INTERNAL);
        if (appViewBytes != null) {
            byte[] updated = patchAppViewAspectScalar(appViewBytes);
            if (updated != null) {
                classBytes.put(APPVIEW_INTERNAL, updated);
                patched++;
            }
        }

        for (Map.Entry<String, byte[]> entry : classBytes.entrySet()) {
            if (APPVIEW_INTERNAL.equals(entry.getKey())) {
                continue;
            }
            byte[] updated = patchTumbleGravityIfMatched(entry.getValue());
            if (updated != null) {
                entry.setValue(updated);
                patched++;
            }
        }

        return patched;
    }

    /**
     * Inside {@code AppView.b(II)V}, inserts {@code WidescreenHook.clampAspectScalar(F)F}
     * right before {@code PUTSTATIC AppView.q:F} (zero net stack delta).
     */
    private static byte[] patchAppViewAspectScalar(byte[] raw) {
        final boolean[] modified = { false };
        ClassReader cr = new ClassReader(raw);
        ClassWriter cw = new ClassWriter(cr, 0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, ex);
                if (!"(II)V".equals(desc) || (access & Opcodes.ACC_STATIC) == 0) {
                    return mv;
                }
                return new MethodVisitor(Opcodes.ASM9, mv) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                        if (opcode == Opcodes.PUTSTATIC
                                && APPVIEW_INTERNAL.equals(owner)
                                && "q".equals(fName)
                                && "F".equals(fDesc)) {
                            super.visitMethodInsn(
                                    Opcodes.INVOKESTATIC,
                                    HOOK_INTERNAL,
                                    "clampAspectScalar",
                                    "(F)F",
                                    false);
                            modified[0] = true;
                        }
                        super.visitFieldInsn(opcode, owner, fName, fDesc);
                    }
                };
            }
        }, 0);
        return modified[0] ? cw.toByteArray() : null;
    }

    /**
     * Matches any method computing {@code AppView.m * -13.0f} (or {@code -13.0f * AppView.m})
     * and wraps the {@code GETSTATIC AppView.m:F} value with {@code clampTumbleGravityRatio(F)F}.
     */
    private static byte[] patchTumbleGravityIfMatched(byte[] raw) {
        ClassNode cn = new ClassNode();
        new ClassReader(raw).accept(cn, 0);

        boolean modified = false;
        for (MethodNode mn : cn.methods) {
            if (mn.instructions == null || mn.instructions.size() < 3) {
                continue;
            }
            for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.GETSTATIC && insn instanceof FieldInsnNode fi
                        && APPVIEW_INTERNAL.equals(fi.owner)
                        && "m".equals(fi.name)
                        && "F".equals(fi.desc)) {
                    AbstractInsnNode next1 = nextReal(insn.getNext());
                    AbstractInsnNode next2 = next1 != null ? nextReal(next1.getNext()) : null;
                    AbstractInsnNode prev1 = prevReal(insn.getPrevious());

                    boolean patternA = isNeg13(next1) && next2 != null && next2.getOpcode() == Opcodes.FMUL;
                    boolean patternB = isNeg13(prev1) && next1 != null && next1.getOpcode() == Opcodes.FMUL;
                    if (patternA || patternB) {
                        mn.instructions.insert(fi, new MethodInsnNode(
                                Opcodes.INVOKESTATIC,
                                HOOK_INTERNAL,
                                "clampTumbleGravityRatio",
                                "(F)F",
                                false));
                        modified = true;
                    }
                }
            }
        }
        if (!modified) {
            return null;
        }
        ClassWriter cw = new ClassWriter(0);
        cn.accept(cw);
        return cw.toByteArray();
    }

    private static boolean isNeg13(AbstractInsnNode node) {
        return node instanceof LdcInsnNode ldc && Float.valueOf(-13.0f).equals(ldc.cst);
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode n) {
        while (n != null && n.getOpcode() == -1) {
            n = n.getNext();
        }
        return n;
    }

    private static AbstractInsnNode prevReal(AbstractInsnNode n) {
        while (n != null && n.getOpcode() == -1) {
            n = n.getPrevious();
        }
        return n;
    }
}
