import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.PathIterator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Optional asset authoring tool; the checked-in vector needs no runtime font/library. */
class GenerateTvBanner {
    public static void main(String[] args) throws Exception {
        var font = new Font(Font.SANS_SERIF, Font.BOLD, 27);
        var shape = font.createGlyphVector(new FontRenderContext(null, true, true), "GlimStats").getOutline(130, 101);
        var data = new StringBuilder();
        double[] coords = new double[6];
        for (var it = shape.getPathIterator(null); !it.isDone(); it.next()) {
            int segment = it.currentSegment(coords);
            data.append("MLQCZ".charAt(segment));
            int count = new int[]{2, 2, 4, 6, 0}[segment];
            for (int i = 0; i < count; i++) {
                if (i > 0) data.append(',');
                data.append(String.format(Locale.ROOT, "%.2f", coords[i]));
            }
        }
        String foreground = Files.readString(Path.of("app/res/drawable/ic_stats_foreground.xml"));
        String paths = foreground.substring(foreground.indexOf("    <path"), foreground.indexOf("</vector>"));
        String banner = "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\" android:width=\"160dp\" android:height=\"90dp\" android:viewportWidth=\"320\" android:viewportHeight=\"180\">\n"
            + "    <path android:fillColor=\"@color/icon_background\" android:pathData=\"M0,0h320v180H0z\"/>\n"
            + "    <group android:translateX=\"10\" android:translateY=\"17\" android:scaleX=\"1.35\" android:scaleY=\"1.35\">\n" + paths + "    </group>\n"
            + "    <path android:fillColor=\"#EEF4FA\" android:pathData=\"" + data + "\"/>\n</vector>\n";
        Files.writeString(Path.of("app/res/drawable/tv_banner.xml"), banner);
    }
}
