
package services;

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;

/**
 * The only class that touches ZXing. It uses reflection, so the project
 * compiles and runs even if the ZXing core jar is not on the build path
 * (generate() then returns null).
 *
 * To remove ZXing completely, delete this class and its call
 * in BoardingPassService.
 */
public final class QrCodeGenerator {

    private QrCodeGenerator() {
    }

    public static boolean isAvailable() {
        try {
            Class.forName("com.google.zxing.qrcode.QRCodeWriter");
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /**
     * Returns a black/white QR image, or null when ZXing is missing
     * or encoding fails.
     */
    public static BufferedImage generate(String text, int size) {
        try {
            Class<?> writerClass =
                    Class.forName("com.google.zxing.qrcode.QRCodeWriter");

            Class<?> formatClass =
                    Class.forName("com.google.zxing.BarcodeFormat");

            Object qrFormat = formatClass.getField("QR_CODE").get(null);
            Object writer = writerClass.getDeclaredConstructor().newInstance();

            Object matrix = writerClass.getMethod(
                    "encode", String.class, formatClass, int.class, int.class
            ).invoke(writer, text, qrFormat, size, size);

            Class<?> matrixClass = matrix.getClass();
            Method get = matrixClass.getMethod("get", int.class, int.class);

            int width = (Integer) matrixClass.getMethod("getWidth").invoke(matrix);
            int height = (Integer) matrixClass.getMethod("getHeight").invoke(matrix);

            BufferedImage image = new BufferedImage(
                    width, height, BufferedImage.TYPE_INT_RGB
            );

            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    boolean dark = (Boolean) get.invoke(matrix, x, y);
                    image.setRGB(x, y, dark ? 0x000000 : 0xFFFFFF);
                }
            }

            return image;

        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }
}
