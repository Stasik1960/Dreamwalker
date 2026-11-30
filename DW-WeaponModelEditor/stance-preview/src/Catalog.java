package stance;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

final class Catalog {
    static final Map<String, Catalog> ITEMS = load();
    final String id, mod, title, model, renderer, fireSound, reloadSound, rendererArguments;
    final int visualCapacity;
    final boolean twoHanded;
    final float[][] raw;
    final float[][] decorated;

    private Catalog(String[] row) {
        id = row[0];
        twoHanded = "2".equals(row[1]);
        mod = "HandmadeGuns";
        title = model = renderer = fireSound = reloadSound = rendererArguments = "";
        visualCapacity = 0;
        raw = matrices(row[2]);
        decorated = "-".equals(row[3]) ? raw : matrices(row[3]);
    }

    private Catalog(String[] row, String namespace) {
        if (row.length != 9) throw new IllegalArgumentException("Bad TechGuns catalog row");
        id = row[0];
        mod = namespace;
        twoHanded = "2".equals(row[1]);
        title = row[2];
        model = row[3];
        renderer = row[4];
        fireSound = row[5];
        reloadSound = row[6];
        visualCapacity = Integer.parseInt(row[7]);
        rendererArguments = row[8];
        raw = decorated = null;
    }

    boolean isTechGun() { return "dwstancesample".equals(mod); }
    boolean isDual() { return isTechGun() && renderer.endsWith("Akimbo"); }
    String key() { return mod + ":" + id; }

    private static float[][] matrices(String text) {
        String[] numbers = text.split(" ");
        if (numbers.length != 64) throw new IllegalArgumentException("Expected four pose matrices");
        float[][] result = new float[4][16];
        for (int i = 0; i < numbers.length; i++) result[i / 16][i % 16] = Float.parseFloat(numbers[i]);
        return result;
    }

    private static Map<String, Catalog> load() {
        Map<String, Catalog> items = new LinkedHashMap<String, Catalog>();
        read(items, "/stance/poses.tsv", false);
        read(items, "/stance/techguns.tsv", true);
        return items;
    }

    private static void read(Map<String, Catalog> items, String file, boolean techGuns) {
        InputStream source = Catalog.class.getResourceAsStream(file);
        if (source == null && techGuns) return;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] columns = line.split("\\t", -1);
                Catalog entry = techGuns ? new Catalog(columns, "dwstancesample") : new Catalog(columns);
                if (items.put(entry.key(), entry) != null)
                    throw new IllegalArgumentException("Duplicate weapon " + entry.id);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read bundled item poses", e);
        }
    }
}
