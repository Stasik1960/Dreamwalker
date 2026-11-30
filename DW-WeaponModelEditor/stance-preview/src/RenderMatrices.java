package stance;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

final class RenderMatrices {
    static Map<String, FloatBuffer[]> load(String resource, int columns) {
        Map<String, FloatBuffer[]> result = new HashMap<String, FloatBuffer[]>();
        InputStream source = RenderMatrices.class.getResourceAsStream(resource);
        if (source == null) return result;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                String[] fields = line.split("\t");
                FloatBuffer[] matrices = new FloatBuffer[columns];
                if (fields.length == 2 && columns == 4) {
                    String[] values = fields[1].split(" ");
                    if (values.length != columns * 16) throw new IOException("Malformed pose " + fields[0]);
                    for (int i = 0; i < columns; i++) matrices[i] = buffer(values, i * 16);
                } else {
                    if (fields.length != columns + 1) throw new IOException("Malformed pose row " + fields[0]);
                    for (int i = 0; i < columns; i++) matrices[i] = buffer(fields[i + 1].split(" "), 0);
                }
                result.put(fields[0], matrices);
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read " + resource, error);
        }
        return result;
    }

    private static FloatBuffer buffer(String[] values, int first) {
        FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
        for (int i = first; i < first + 16; i++) buffer.put(Float.parseFloat(values[i]));
        buffer.flip();
        return buffer;
    }

    static void apply(FloatBuffer matrix) {
        matrix.rewind();
        GL11.glMultMatrix(matrix);
    }
}
