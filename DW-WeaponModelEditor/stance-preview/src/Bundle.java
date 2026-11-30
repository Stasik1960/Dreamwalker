package stance;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import java.util.zip.*;
import java.util.stream.Stream;

/** HMG needs real files. Materialize the bundled packs once per content revision. */
public final class Bundle {
    private static final String DIR="/assets/dwstancesample/bundle/";
    private static Path lastGame;
    private static String lastPath;

    public static synchronized String path(File gameDir) {
        Path game=gameDir.toPath().toAbsolutePath().normalize();
        if (game.equals(lastGame)) return lastPath;
        try {
            String hash;
            try (BufferedReader r=new BufferedReader(new InputStreamReader(resource("packs.sha256"),StandardCharsets.US_ASCII))) {
                hash=r.readLine();
            }
            if (hash==null || !hash.matches("[0-9a-f]{64}")) throw new IOException("Bad embedded content hash");
            Path base=game.resolve(".cache/dreamwalker");
            Files.createDirectories(base);
            Path root=base.resolve(hash);
            try (FileChannel file=FileChannel.open(base.resolve(hash+".lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
                 FileLock lock=file.lock()) {
                if (!Files.isRegularFile(root.resolve(".complete"))) unpack(base,root);
            }
            lastPath=game.relativize(root).toString();
            lastGame=game;
            return lastPath;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot prepare bundled DreamWalker packs in "+game,e);
        }
    }
    private static InputStream resource(String name) throws IOException {
        InputStream stream=Bundle.class.getResourceAsStream(DIR+name);
        if(stream==null) throw new IOException("Missing embedded "+name);
        return stream;
    }
    private static void unpack(Path base,Path root) throws IOException {
        Path temp=Files.createTempDirectory(base,".unpack-");
        try {
            try (ZipInputStream zip=new ZipInputStream(new BufferedInputStream(resource("packs.zip")))) {
                for (ZipEntry e; (e=zip.getNextEntry())!=null;) {
                    String name=e.getName();
                    Path target=temp.resolve(name).normalize();
                    if(name.indexOf('\\')>=0 || name.indexOf(':')>=0 || !target.startsWith(temp) || target.equals(temp))
                        throw new IOException("Unsafe bundle path: "+name);
                    if (e.isDirectory()) Files.createDirectories(target);
                    else {
                        Files.createDirectories(target.getParent());
                        Files.copy(zip,target);
                    }
                }
            }
            Files.write(temp.resolve(".complete"),root.getFileName().toString().getBytes(StandardCharsets.US_ASCII));
            try {
                Files.move(temp,root,StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp,root);
            }
        } finally {
            if(Files.exists(temp)) {
                try(Stream<Path> paths=Files.walk(temp)) {
                    for(Path p : paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.deleteIfExists(p);
                }
            }
        }
    }
}
