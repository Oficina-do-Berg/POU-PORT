package com.google.android.ump;

import android.app.Activity;
import android.content.Context;

/**
 * Ad-free desktop implementation of Google UMP Consent SDK.
 * Always reports ads disabled and immediately resolves consent callbacks so Pou's onboarding
 * and privacy flows complete instantly without hanging on network consent checks.
 */
public final class UserMessagingPlatform {

    private static final ConsentInformation DESKTOP_CONSENT = new ConsentInformation() {
        @Override
        public boolean canRequestAds() {
            return false;
        }

        @Override
        public PrivacyOptionsRequirementStatus getPrivacyOptionsRequirementStatus() {
            return PrivacyOptionsRequirementStatus.NOT_REQUIRED;
        }

        @Override
        public boolean isConsentFormAvailable() {
            return false;
        }

        @Override
        public void reset() {
        }

        @Override
        public void requestConsentInfoUpdate(
                Activity activity,
                ConsentRequestParameters params,
                OnConsentInfoUpdateSuccessListener successListener,
                OnConsentInfoUpdateFailureListener failureListener) {
            if (failureListener != null) {
                failureListener.onConsentInfoUpdateFailure(new FormError(0, "Ads disabled on PC"));
            }
        }
    };

    private UserMessagingPlatform() {
    }

    public static ConsentInformation getConsentInformation(Context context) {
        return DESKTOP_CONSENT;
    }

    public static void loadAndShowConsentFormIfRequired(
            Activity activity,
            ConsentForm.OnConsentFormDismissedListener listener) {
        if (listener != null) {
            listener.onConsentFormDismissed(null);
        }
    }

    public static void showPrivacyOptionsForm(
            Activity activity,
            ConsentForm.OnConsentFormDismissedListener listener) {
        if (listener != null) {
            listener.onConsentFormDismissed(null);
        }
    }
}
