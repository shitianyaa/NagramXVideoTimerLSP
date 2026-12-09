package android.graphics;

/** Provides a fake bitmap for the ordinary-thumbnail branch of JVM hook tests. */
public final class BitmapFactory {
    public static Bitmap nextDecoded;

    private BitmapFactory() {}

    public static Bitmap decodeByteArray(byte[] bytes, int offset, int length) {
        return nextDecoded;
    }
}
