package stance;

public final class FactoryResources {
    // The two packs ship different R700 meshes under the same HMG resource name.
    // Select the original Addfixing mesh before HMG constructs SR_sample's animated parts.
    public static String forGun(String path, String id) {
        if (!"SR_sample".equals(id)) return path;
        String prefix = "handmadeguns:textures/model/";
        if (path.equalsIgnoreCase(prefix+"R700.mqo"))
            return "dwstancesample:textures/model/sr_sample/R700.mqo";
        if (path.equalsIgnoreCase(prefix+"R700.png"))
            return "dwstancesample:textures/model/sr_sample/R700.png";
        return path;
    }
}
