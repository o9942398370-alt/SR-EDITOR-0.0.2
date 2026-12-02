package dev.servers.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Installs a Bedrock .mcpack into a server and enables it for the configured world. */
public final class PackInstaller {
    public static final class ManifestInfo {
        public final String uuid;
        public final int[] version;
        public final boolean resourcePack;
        ManifestInfo(String uuid, int[] version, boolean resourcePack) {
            this.uuid = uuid;
            this.version = version;
            this.resourcePack = resourcePack;
        }
    }

    private PackInstaller() {}

    public static ManifestInfo readManifest(File packRoot) throws IOException {
        File manifest = new File(packRoot, "manifest.json");
        if (!manifest.isFile()) throw new IOException("manifest.json was not found");
        if (manifest.length() > 512_000) throw new IOException("Pack manifest is larger than 512 KB");
        try (FileInputStream in = new FileInputStream(manifest)) {
            byte[] bytes = new byte[(int) manifest.length()];
            int offset = 0;
            while (offset < bytes.length) {
                int n = in.read(bytes, offset, bytes.length - offset);
                if (n < 0) break;
                offset += n;
            }
            JSONObject root = new JSONObject(new String(bytes, 0, offset, StandardCharsets.UTF_8));
            JSONObject header = root.getJSONObject("header");
            String uuid = header.optString("uuid", "").trim();
            if (uuid.isEmpty()) throw new IOException("The pack header is missing its UUID");
            JSONArray versionJson = header.optJSONArray("version");
            if (versionJson == null || versionJson.length() < 3) throw new IOException("The pack version must contain three numbers");
            int[] version = new int[]{versionJson.optInt(0, -1), versionJson.optInt(1, -1), versionJson.optInt(2, -1)};
            if (version[0] < 0 || version[1] < 0 || version[2] < 0) throw new IOException("The pack version is invalid");
            JSONArray modules = root.optJSONArray("modules");
            String type = "";
            if (modules != null) for (int i = 0; i < modules.length(); i++) {
                String candidate = modules.optJSONObject(i) == null ? "" : modules.optJSONObject(i).optString("type", "");
                if ("resources".equalsIgnoreCase(candidate) || "data".equalsIgnoreCase(candidate)) { type = candidate; break; }
            }
            if (type.isEmpty()) throw new IOException("The pack modules did not identify a resource or behavior pack");
            return new ManifestInfo(uuid, version, "resources".equalsIgnoreCase(type));
        } catch (org.json.JSONException error) {
            throw new IOException("The Bedrock pack manifest is invalid", error);
        }
    }

    public static String install(File packDirectory, File serverDirectory) throws IOException {
        ManifestInfo info = readManifest(packDirectory);
        File serverRoot = ServerRepository.findRunnableRoot(serverDirectory, 5);
        if (serverRoot == null) throw new IOException("The selected folder is not a supported Bedrock server");
        File properties = new File(serverRoot, "server.properties");
        String worldName = "Bedrock level";
        if (properties.isFile()) {
            java.util.Properties values = new java.util.Properties();
            try (FileInputStream in = new FileInputStream(properties)) { values.load(in); }
            worldName = values.getProperty("level-name", worldName).trim();
        }
        File world = new File(new File(serverRoot, "worlds"), worldName);
        if (!world.isDirectory()) throw new IOException("World folder not found: " + worldName + ". Start the server once to create it, then install the pack.");

        String folderName = ServerRepository.safeName(packDirectory.getName(), "Pack");
        File packTypeRoot = new File(serverRoot, info.resourcePack ? "resource_packs" : "behavior_packs");
        if (!packTypeRoot.isDirectory() && !packTypeRoot.mkdirs()) throw new IOException("Could not create pack folder");
        File destination = new File(packTypeRoot, folderName);
        File staging = new File(packTypeRoot, ".install-" + System.nanoTime());
        File backup = new File(packTypeRoot, ".backup-" + System.nanoTime());
        boolean movedOld = false;
        boolean movedNew = false;
        String listName = info.resourcePack ? "world_resource_packs.json" : "world_behavior_packs.json";
        File listFile = new File(world, listName);
        try {
            copyDirectory(packDirectory, staging);
            if (destination.exists()) {
                if (!destination.renameTo(backup)) throw new IOException("Could not stage the previous pack safely");
                movedOld = true;
            }
            if (!staging.renameTo(destination)) throw new IOException("Could not finalize the new pack folder");
            movedNew = true;

            JSONArray list = readArray(listFile);
            for (int i = list.length() - 1; i >= 0; i--) {
                JSONObject item = list.optJSONObject(i);
                if (item != null && info.uuid.equalsIgnoreCase(item.optString("pack_id", ""))) list.remove(i);
            }
            JSONObject entry = new JSONObject();
            entry.put("pack_id", info.uuid);
            entry.put("version", new JSONArray(Arrays.asList(info.version[0], info.version[1], info.version[2])));
            list.put(entry);
            writeArrayAtomically(listFile, list);

            if (movedOld) ServerRepository.deleteRecursively(backup);
            return "Installed " + folderName + " into " + (info.resourcePack ? "resource_packs" : "behavior_packs");
        } catch (Exception error) {
            if (movedNew) ServerRepository.deleteRecursively(destination);
            if (movedOld && backup.exists() && !backup.renameTo(destination)) {
                throw new IOException("Pack update failed and the previous pack could not be restored from " + backup.getAbsolutePath(), error);
            }
            ServerRepository.deleteRecursively(staging);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Could not install the Bedrock pack", error);
        }
    }

    private static JSONArray readArray(File file) throws IOException {
        if (!file.isFile()) return new JSONArray();
        if (file.length() > 1_000_000) throw new IOException("World pack list is unexpectedly large");
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] bytes = new byte[(int) file.length()];
            int offset = 0;
            while (offset < bytes.length) {
                int n = in.read(bytes, offset, bytes.length - offset);
                if (n < 0) break;
                offset += n;
            }
            return new JSONArray(new String(bytes, 0, offset, StandardCharsets.UTF_8));
        } catch (org.json.JSONException error) {
            throw new IOException("The world's pack list is invalid JSON", error);
        }
    }

    private static void writeArrayAtomically(File file, JSONArray array) throws IOException {
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write((array.toString(2) + "\n").getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (org.json.JSONException error) {
            throw new IOException("Could not format world pack list", error);
        }
        try {
            try {
                java.nio.file.Files.move(temp.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                java.nio.file.Files.move(temp.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new IOException("Could not safely replace the world's pack list", error);
        }
    }

    private static void copyDirectory(File source, File destination) throws IOException {
        if (!destination.exists() && !destination.mkdirs()) throw new IOException("Could not create pack destination");
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Could not read pack files");
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (child.isDirectory()) copyDirectory(child, target);
            else {
                try (FileInputStream in = new FileInputStream(child); FileOutputStream out = new FileOutputStream(target)) {
                    byte[] buffer = new byte[32 * 1024];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.getFD().sync();
                }
            }
        }
    }
}
