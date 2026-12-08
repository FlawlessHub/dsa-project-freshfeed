import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Storage is anchored to this compiled project's folder, not the shell working directory. */
public class OnlineStorage {
    public static Path projectRoot() throws IOException {
        try {
            Path directory = Paths.get(OnlineStorage.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            while (directory != null) {
                if (Files.isRegularFile(directory.resolve("src/OnlineStorage.java"))) return directory.toRealPath();
                directory = directory.getParent();
            }
        } catch (Exception ignored) { }
        throw new IOException("Open the freshfeed-youtube project and run its FreshFeedApp class.");
    }
    public static Path file() throws IOException { return projectRoot().resolve("data-youtube/freshfeed.properties"); }
}
