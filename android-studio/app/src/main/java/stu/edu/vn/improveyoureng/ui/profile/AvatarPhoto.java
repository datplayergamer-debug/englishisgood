package stu.edu.vn.improveyoureng.ui.profile;

import android.content.ContentResolver;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.util.TypedValue;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import stu.edu.vn.improveyoureng.R;

final class AvatarPhoto {
    private static final int SIDE = 256;
    private static final int MAX_BYTES = 45 * 1024;

    private AvatarPhoto() {}

    static byte[] fromUri(ContentResolver resolver, Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Unreadable image");

        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        int longest = Math.max(options.outWidth, options.outHeight);
        while (longest / options.inSampleSize > SIDE * 2) options.inSampleSize *= 2;
        Bitmap image;
        try (InputStream input = resolver.openInputStream(uri)) {
            image = BitmapFactory.decodeStream(input, null, options);
        }
        if (image == null) throw new IOException("Unreadable image");

        Matrix orientation = orientation(resolver, uri);
        if (!orientation.isIdentity()) {
            image = Bitmap.createBitmap(image, 0, 0, image.getWidth(), image.getHeight(), orientation, true);
        }
        Bitmap square = ThumbnailUtils.extractThumbnail(image, SIDE, SIDE);
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        for (int quality = 88; quality >= 40; quality -= 12) {
            jpeg.reset();
            if (square.compress(Bitmap.CompressFormat.JPEG, quality, jpeg) && jpeg.size() <= MAX_BYTES) {
                return jpeg.toByteArray();
            }
        }
        throw new IOException("Image size limit");
    }

    private static Matrix orientation(ContentResolver resolver, Uri uri) {
        Matrix matrix = new Matrix();
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) return matrix;
            int value = new ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (value) {
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: matrix.setScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_180: matrix.setRotate(180); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: matrix.setScale(1, -1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE: matrix.setRotate(90); matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_90: matrix.setRotate(90); break;
                case ExifInterface.ORIENTATION_TRANSVERSE: matrix.setRotate(270); matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_270: matrix.setRotate(270); break;
                default: break;
            }
        } catch (IOException ignored) {
            // A readable image without EXIF needs no rotation.
        }
        return matrix;
    }

    static void show(ImageView view, byte[] jpeg) {
        Bitmap image = jpeg == null ? null : BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
        if (image == null) {
            Resources resources = view.getResources();
            int padding = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10,
                    resources.getDisplayMetrics()));
            view.setPadding(padding, padding, padding, padding);
            view.setImageResource(R.drawable.ic_nav_profile);
        } else {
            view.setPadding(0, 0, 0, 0);
            view.setImageBitmap(image);
        }
    }
}
