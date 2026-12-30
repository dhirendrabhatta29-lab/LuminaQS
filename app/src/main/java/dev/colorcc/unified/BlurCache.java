package dev.colorcc.unified;

public final class BlurCache {

    public interface Host<O> {
        void add(O o);

        boolean alive(O o);

        void remove(O o);
    }

    private BlurCache() {
    }

    public static String shape(int i, int i2, int i3) {
        return i + "x" + i2 + "@" + i3;
    }

    public static boolean keepOffscreen(boolean z, String str, String str2) {
        return z && str != null && str.equals(str2);
    }

    public static final class Slot<O> {
        private final Host<O> host;
        private O registered;

        public Slot(Host<O> host) {
            this.host = host;
        }

        public void attach(O o) {
            if (o == null) {
                return;
            }
            if (this.registered == o && this.host.alive(o)) {
                return;
            }
            detach();
            if (this.host.alive(o)) {
                this.host.add(o);
                this.registered = o;
            }
        }

        public void detach() {
            O o = this.registered;
            this.registered = null;
            if (o == null || !this.host.alive(o)) {
                return;
            }
            this.host.remove(o);
        }

        public boolean registered() {
            return this.registered != null;
        }
    }
}
