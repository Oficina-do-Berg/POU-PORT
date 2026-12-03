package com.google.android.ump;

import android.app.Activity;

public interface ConsentInformation {

    enum PrivacyOptionsRequirementStatus {
        UNKNOWN,
        NOT_REQUIRED,
        REQUIRED
    }

    interface OnConsentInfoUpdateSuccessListener {
        void onConsentInfoUpdateSuccess();
    }

    interface OnConsentInfoUpdateFailureListener {
        void onConsentInfoUpdateFailure(FormError requestConsentError);
    }

    boolean canRequestAds();

    PrivacyOptionsRequirementStatus getPrivacyOptionsRequirementStatus();

    boolean isConsentFormAvailable();

    void reset();

    void requestConsentInfoUpdate(
            Activity activity,
            ConsentRequestParameters params,
            OnConsentInfoUpdateSuccessListener successListener,
            OnConsentInfoUpdateFailureListener failureListener);
}
