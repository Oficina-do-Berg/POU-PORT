package com.google.android.ump;

public class ConsentRequestParameters {
    private final boolean tagForUnderAgeOfConsent;
    private final ConsentDebugSettings debugSettings;

    private ConsentRequestParameters(boolean tagForUnderAgeOfConsent, ConsentDebugSettings debugSettings) {
        this.tagForUnderAgeOfConsent = tagForUnderAgeOfConsent;
        this.debugSettings = debugSettings;
    }

    public boolean isTagForUnderAgeOfConsent() {
        return tagForUnderAgeOfConsent;
    }

    public ConsentDebugSettings getConsentDebugSettings() {
        return debugSettings;
    }

    public static class Builder {
        private boolean tagForUnderAgeOfConsent;
        private ConsentDebugSettings debugSettings;

        public Builder() {
        }

        public Builder setTagForUnderAgeOfConsent(boolean underAgeOfConsent) {
            this.tagForUnderAgeOfConsent = underAgeOfConsent;
            return this;
        }

        public Builder setConsentDebugSettings(ConsentDebugSettings debugSettings) {
            this.debugSettings = debugSettings;
            return this;
        }

        public ConsentRequestParameters build() {
            return new ConsentRequestParameters(tagForUnderAgeOfConsent, debugSettings);
        }
    }
}
