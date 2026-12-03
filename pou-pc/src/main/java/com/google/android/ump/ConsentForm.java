package com.google.android.ump;

import android.app.Activity;

public interface ConsentForm {
    interface OnConsentFormDismissedListener {
        void onConsentFormDismissed(FormError formError);
    }

    void show(Activity activity, OnConsentFormDismissedListener listener);
}
