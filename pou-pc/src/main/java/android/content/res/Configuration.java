package android.content.res;

import java.util.Locale;
import java.util.Objects;

/** Android Configuration holding active {@link Locale}. */
public class Configuration {
    public Locale locale = Locale.getDefault();

    public Configuration() {}

    public Configuration(Configuration o) {
        if (o != null) {
            this.locale = o.locale;
        }
    }

    public void setLocale(Locale loc) {
        this.locale = loc != null ? loc : Locale.ROOT;
    }

    public boolean equals(Configuration that) {
        if (this == that) {
            return true;
        }
        if (that == null) {
            return false;
        }
        return Objects.equals(this.locale, that.locale);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Configuration c && equals(c);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(locale);
    }
}
