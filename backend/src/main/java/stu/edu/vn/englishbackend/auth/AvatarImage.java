package stu.edu.vn.englishbackend.auth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

final class AvatarImage {
    private static final int MAX_BYTES = 45 * 1024;
    static final int MAX_ENCODED_LENGTH = MAX_BYTES * 4 / 3;
    private static final int MAX_SIDE = 256;

    private AvatarImage() {}

    static byte[] read(String encoded) {
        if (encoded.length() > MAX_ENCODED_LENGTH) throw invalid();
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded);
            if (bytes.length < 3 || bytes[0] != (byte) 0xff || bytes[1] != (byte) 0xd8) throw invalid();

            var reader = ImageIO.getImageReadersByFormatName("JPEG").next();
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width != height || width < 1 || width > MAX_SIDE) throw invalid();

                var image = reader.read(0);
                var jpeg = new ByteArrayOutputStream();
                // Encode pixels only so camera metadata is left out of the stored photo.
                try (var output = new MemoryCacheImageOutputStream(jpeg)) {
                    if (!ImageIO.write(image, "JPEG", output)) throw invalid();
                }
                if (jpeg.size() > MAX_BYTES) throw invalid();
                return jpeg.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw invalid();
        }
    }

    private static AuthFailure invalid() {
        return new AuthFailure(422, "AVATAR_INVALID", "Ảnh đại diện không hợp lệ. Hãy chọn hoặc chụp lại ảnh.");
    }
}
