package org.rawedit.unitseditor;

import javafx.application.Platform;
import org.apache.commons.io.FilenameUtils;
import org.apache.tika.Tika;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.components.editors.alamo.AlamoFiles;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.RenderResources;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.data.IdentifierIndex;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.docs.LuaDocumentation;
import org.rawedit.unitseditor.docs.XmlDocumentation;
import org.rawedit.unitseditor.docs.core.AbstractDocumentationProvider;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.global.GameConstants;
import org.rawedit.unitseditor.global.GameObjectFiles;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.HardpointData;
import org.rawedit.unitseditor.hardpoints.projectiles.ProjectileData;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.parser.EaWLuaParser;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.rawedit.unitseditor.util.file.FileWatcher;
import org.rawedit.unitseditor.vfs.GameLocator;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class Instance {

    private static final Logger log = Logger.getClientInstance();

    private static final String HARDPOINTS_ID = "HARDPOINTS";
    private static final String GAME_CONSTANTS_ID = "GAME_CONSTANTS";
    private static final String PROJECTILES_ID = "PROJECTILES";
    private static final String GAME_OBJECTS_ID = "GAME_OBJECTS";
    private static final String LOCALIZATION_ID = "LOCALIZATION";
    private static final String MEGA_TEXTURE_ID = "MEGA_TEXTURE";
    private static final String INDEXING_ID = "INDEXING";
    private static final String RESOURCES_ID = "RESOURCES";

    private static final Set<String> RENDERED_TYPES = Set.of("dds", "tga", "fx", "fxo", "fxh");
    private static final Set<String> INDEXED_TYPES = Set.of("xml", "alo", "mtd", "dat", "lua");


    private static final List<BiConsumer<File, EditorDestination<?>>> openEditorListeners = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<File, String>> forceOpenEditorListeners = new CopyOnWriteArrayList<>();
    private static final List<Consumer<Boolean>> closeSidePanelListeners = new CopyOnWriteArrayList<>();
    private static final List<Consumer<String>> handbookListeners = new CopyOnWriteArrayList<>();
    private static final List<Consumer<List<File>>> filesChangedListeners = new CopyOnWriteArrayList<>();
    private static final Map<String, AbstractDocumentationProvider> documentationProviders = new ConcurrentHashMap<>();

    private static volatile IdentifierIndex identifiers = new IdentifierIndex(Instance::binaryKeys);

    public static final Tika tika = new Tika();
    public static final Path knowledge = Path.of(System.getProperty("user.home"), ".ue", "copilot", "knowledge");
    public static final Path knowledgeIndex = Path.of(System.getProperty("user.home"), ".ue", "copilot", "index");

    public static volatile Project project;
    public static volatile FileWatcher fileWatcher;

    private static volatile ResourceIndex resources;
    private static volatile HardpointData hardpointData;
    private static volatile GameConstants gameConstants;
    private static volatile ProjectileData projectileData;
    private static volatile GameObjectFiles gameObjectFiles;
    private static volatile DATLanguageCollection datLanguageCollection;
    private static volatile MegaTextureDirectory megaTextureDirectory;

    private static EaWLuaParser luaParser = new EaWLuaParser();

    /** Runs index updates one after the other, in the order of the changes. */
    private static final ExecutorService indexUpdates = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Index updates");
        thread.setDaemon(true);
        return thread;
    });

    /** Completed as soon as the project is loaded and indexed, also if some of its files could not be read. */
    private static volatile CompletableFuture<Void> loaded = new CompletableFuture<>();

    /**
     * Loads and indexes the current project in the background. Must be called on the JavaFX thread.
     */
    public static void loadResources() {
        if (project == null || project.path().isEmpty()) {
            throw new IllegalStateException("No project loaded.");
        }
        String workspace = project.workspace();
        loaded = new CompletableFuture<>();
        identifiers = new IdentifierIndex(Instance::binaryKeys);
        startFileWatcher();

        CompletableFuture<Void> result = loaded;
        // The resources come first, because the others fall back to the game's files
        load(RESOURCES_ID, "load.resources", Instance::buildResources)
                .thenCompose(v -> CompletableFuture.allOf(
                        load(HARDPOINTS_ID, "load.hardpoints", () -> {
                            HardpointData data = new HardpointData(workspace);
                            data.getData();
                            hardpointData = data;
                        }),
                        load(GAME_CONSTANTS_ID, "load.constants", () -> gameConstants = new GameConstants()),
                        loadProjectileData(),
                        load(GAME_OBJECTS_ID, "load.objects",
                                () -> gameObjectFiles = new GameObjectFiles(workspace)),
                        load(LOCALIZATION_ID, "load.texts",
                                () -> datLanguageCollection = new DATLanguageCollection(workspace)),
                        load(MEGA_TEXTURE_ID, "load.icons",
                                () -> megaTextureDirectory = new MegaTextureDirectory(workspace))
                ))
                .thenCompose(v -> load(INDEXING_ID, "load.index", Instance::indexProject))
                .whenComplete((v, e) -> result.complete(null));
    }

    private static void buildResources() {
        resources = ResourceIndex.build(GameLocator.tiersOf(project), SettingsManager.getInstance()
                .getProject(ProjectSettings.class).getBool(ProjectSettings.KEY_UNLISTED_ARCHIVES));
        AlamoFiles.setResourceProvider(resources);
        ResourceIndex index = resources;
        RenderResources.setProvider(index, path -> {
            ResourceLocation location = index.find(path);
            return location == null ? -1 : index.tiers().indexOf(location.tier());
        });
    }

    /**
     * Completes when {@link #loadResources()} is done. Never fails.
     */
    public static CompletableFuture<Void> whenLoaded() {
        return loaded;
    }

    /**
     * Runs a step of loading on a daemon thread, with a notification that disappears in any case.
     *
     * @return completes after the step, also if it failed: one damaged file must not stop the rest
     */
    private static CompletableFuture<Void> load(String id, String key, LoadStep step) {
        String title = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components", Locale.getDefault(),
                Instance.class.getClassLoader()).getString(key);
        CompletableFuture<Void> done = new CompletableFuture<>();
        CompletableFuture<ProgressNotification> shown = new CompletableFuture<>();
        Runnable show = () -> {
            ProgressNotification notification = ProgressNotificationManager.getInstance()
                    .createNotification(id, title);
            notification.setIndeterminate(true);
            shown.complete(notification);
        };
        if (Platform.isFxApplicationThread()) show.run();
        else Platform.runLater(show);

        Thread thread = new Thread(() -> {
            try {
                step.run();
            } catch (Throwable e) {
                log.error("Failed: " + title);
                log.error(e);
            } finally {
                shown.thenAccept(notification -> Platform.runLater(() -> {
                    notification.setCompleted(true);
                    ProgressNotificationManager.getInstance().removeNotification(id);
                }));
                done.complete(null);
            }
        }, "Load " + id);
        thread.setDaemon(true);
        thread.start();
        return done;
    }

    private interface LoadStep {
        void run() throws Exception;
    }

    /**
     * Shows the progress of a running step, but not more often than anybody can see.
     */
    private static BiConsumer<Integer, Integer> progressOf(String id) {
        long[] last = {0};
        return (current, total) -> {
            long now = System.currentTimeMillis();
            if (now - last[0] < 50 && !current.equals(total)) return;
            last[0] = now;
            Platform.runLater(() -> {
                ProgressNotification notification = ProgressNotificationManager.getInstance().getNotification(id);
                if (notification == null) return;
                notification.setMessage("Indexing File (%d/%d)".formatted(current, total));
                notification.setProgress((double) current / total);
            });
        };
    }

    // ---------------
    // File changes --
    // ---------------

    private static void startFileWatcher() {
        FileWatcher old = fileWatcher;
        if (old != null) old.stop();
        try {
            FileWatcher watcher = new FileWatcher(project.data().toPath(), true);
            watcher.addListener(changes -> updateIndexingData(changes.keySet().stream().map(Path::toFile).toList()));
            watcher.start();
            fileWatcher = watcher;
        } catch (IOException e) {
            fileWatcher = null;
            log.error("Changes from outside will not be noticed.");
            log.error(e);
        }
    }

    /**
     * Adds a listener for changes in the project's files, called on a background thread after the indexes are updated.
     */
    public static void addFilesChangedListener(Consumer<List<File>> listener) {
        filesChangedListeners.add(listener);
    }

    public static void removeFilesChangedListener(Consumer<List<File>> listener) {
        filesChangedListeners.remove(listener);
    }

    /** Shows a page of the handbook, see {@link org.rawedit.unitseditor.docs.DocLinks#idOf}. */
    public static void openHandbook(String id) {
        for (Consumer<String> listener : handbookListeners) listener.accept(id);
    }

    public static void addHandbookListener(Consumer<String> listener) {
        handbookListeners.add(listener);
    }

    public static void removeHandbookListener(Consumer<String> listener) {
        handbookListeners.remove(listener);
    }

    public static void openEditorByIdentifier(IdentifierEntry identifier) {
        String word = identifier.query();
        if (identifier.file().getName().toLowerCase().endsWith(".dat")) {
            // DAT Files open by Entry Key
            openEditor(identifier.file(), word);
        } else if (identifier.file().getName().toLowerCase().endsWith(".mtd")) {
            // MTD Files open by Entry Key
            openEditor(identifier.file(), word);
        } else {
            // Any arbitrary text file open by line and column
            openEditor(identifier.file(), identifier.line(), -1);
        }
    }

    /**
     * Opens an editor for the given file at the specified line and column.
     * <p>
     * Line and column are optional, but if you want to specify a column, you must also specify a line.
     *
     * @param file   The file to open.
     * @param line   The line to navigate to (1-based). Use -1 to ignore.
     * @param column The column to navigate to (0-based). Use -1 to ignore.
     *
     * @implNote Kept for reverse compatibility
     */
    public static void openEditor(File file, int line, int column) {
        Integer[] position;
        if (line >= 0 && column >= 0) {
            position = new Integer[]{line, column};
        } else if (line >= 0) {
            position = new Integer[]{line};
        } else {
            position = new Integer[]{};
        }
        openEditor(file, (Object) position);
    }

    public static void openEditor(File file, Object destinationObj) {
        ResourceCache.ensure(file);
        for (BiConsumer<File, EditorDestination<?>> listener : openEditorListeners) {
            listener.accept(file, EditorDestination.of(destinationObj));
        }
    }

    public static void forceOpenEditor(File file, String type) {
        for (BiConsumer<File, String> listener : forceOpenEditorListeners) {
            listener.accept(file, type);
        }
    }

    public static void closeSidebarPanel(boolean side) {
        for (Consumer<Boolean> listener : closeSidePanelListeners) {
            listener.accept(side);
        }
    }

    /**
     * Adds a listener that is called when an editor should be opened.
     * <p>
     * The listener should receive a file and an int array. The int array contains the line at index 0 and the column at
     * index 1, both are optional.
     *
     * @param listener The listener to add.
     */
    public static void addOpenEditorListener(BiConsumer<File, EditorDestination<?>> listener) {
        openEditorListeners.add(listener);
    }

    public static void removeOpenEditorListener(BiConsumer<File, EditorDestination<?>> listener) {
        openEditorListeners.remove(listener);
    }

    public static void addForceOpenEditorListener(BiConsumer<File, String> listener) {
        forceOpenEditorListeners.add(listener);
    }

    public static void removeForceOpenEditorListener(BiConsumer<File, String> listener) {
        forceOpenEditorListeners.remove(listener);
    }

    public static void addCloseSidePanelListener(Consumer<Boolean> listener) {
        closeSidePanelListeners.add(listener);
    }

    public static void removeCloseSidePanelListener(Consumer<Boolean> listener) {
        closeSidePanelListeners.remove(listener);
    }

    // -------------------
    // Indexing Methods --
    // -------------------

    public static boolean isValidIdentifier(String identifier, String outerTag) {
        return isValidIdentifier(identifier, outerTag, false);
    }

    public static boolean isValidIdentifier(String identifier, String outerTag, boolean queryAllFiles) {
        // Numbers cant be valid identifiers
        if (identifier.chars().allMatch(Character::isDigit)) {
            return false;
        }
        return !listIdentifiers(identifier, outerTag, queryAllFiles).isEmpty();
    }

    public static boolean isValidIdentifier(String identifier, String outerTag, List<File> files) {
        // Numbers cant be valid identifiers
        if (identifier.chars().allMatch(Character::isDigit)) {
            return false;
        }
        return !listIdentifiers(identifier, outerTag, files).isEmpty();
    }

    public static List<IdentifierEntry> listIdentifiers(String identifier, String outerTag) {
        return listIdentifiers(identifier, outerTag, false);
    }

    public static List<IdentifierEntry> listIdentifiers(String identifier, String outerTag, boolean queryAllFiles) {
        List<File> files = new ArrayList<>();
        File xml = FileUtil.findSubFile(project.data(), "XML");
        if (queryAllFiles || gameObjectFiles == null || hardpointData == null) {
            files.addAll(FileUtil.listFilesRecursively(xml, "xml"));
        } else {
            SettingsManager manager = SettingsManager.getInstance();
            ProjectSettings settings = manager.getProject(ProjectSettings.class);
            files.addAll(gameObjectFiles.getGameObjectFiles());
            for (String path : hardpointData.getHardPointFileNames()) {
                files.add(FileUtil.findSubFile(xml, path));
            }
            List<String> projectileFiles = settings.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
            for (String path : projectileFiles) {
                files.add(FileUtil.findSubFile(xml, path));
            }
            // Add more known XML files as needed, e.g.: sfx events
            // Lua Scripts
            files.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(project.data(), "Scripts"), "lua"));
        }
        return listIdentifiers(identifier, outerTag, files);
    }

    public static List<IdentifierEntry> listIdentifiers(String identifier, String outerTag, List<File> files) {
        if (identifier == null || identifier.isEmpty()) {
            return new ArrayList<>();
        }

        List<IdentifierEntry> results = new ArrayList<>();

        if (outerTag != null) {
            switch (outerTag.toUpperCase()) {
                case Tags.SPACE_MODEL_NAME,
                     Tags.GROUND_MODEL_NAME,
                     Tags.MODEL_TO_ATTACH -> {
                    results.addAll(lookUpIdentifier(
                            identifier, FileUtil.findSubFile(project.data(), "Art", "Models", identifier)
                    ));
                }
                case Tags.TEXT_ID,
                     Tags.TOOLTIP_TEXT,
                     Tags.ENCYCLOPEDIA_UNIT_CLASS,
                     Tags.ENCYCLOPEDIA_TEXT -> {
                    String[] languages = datLanguageCollection == null
                            ? new String[0] : datLanguageCollection.getLanguages();
                    for (String lang : languages) {
                        String fileName = "mastertextfile_%s.dat".formatted(lang.toLowerCase());
                        File datFile = FileUtil.findSubFile(project.data(), "Text", fileName);
                        results.addAll(lookUpIdentifier(identifier, datFile));
                    }
                }
                case Tags.ICON_NAME,
                     Tags.RADAR_ICON_NAME -> {
                    results.addAll(lookUpIdentifier(
                            identifier, FileUtil.findSubFile(project.data(), "Art", "Textures", "Mt_commandbar.mtd")
                    ));
                }
            }
        }
        if (results.isEmpty()) {
            // Find in files
            for (File file : files) {
                results.addAll(lookUpIdentifier(identifier, file));
            }
        }
        if (results.isEmpty()) {
            // The game falls back to its own files for everything the mod does not bring along
            results.addAll(identifiers.findBase(identifier));
        }

        return results;
    }

    private static List<IdentifierEntry> lookUpIdentifier(String identifier, File file) {
        return identifiers.find(identifier, file);
    }

    private static void indexProject() {
        File data = project.data();
        List<File> files = new ArrayList<>();
        files.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(data, "XML"), "xml"));
        files.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(data, "Art", "Models"), "alo"));
        files.add(FileUtil.findSubFile(data, "Art", "Textures", "Mt_commandbar.mtd"));
        files.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(data, "Text"), "dat"));
        files.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(data, "Scripts"), "lua"));
        identifiers.index(files, progressOf(INDEXING_ID));
        indexBaseFiles();
        // Also index documentation now that files are available
        loadDocumentationProviders(progressOf(INDEXING_ID));
    }

    /**
     * Indexes what the game and the base mods define and the project does not replace.
     */
    private static void indexBaseFiles() {
        ResourceIndex index = resources;
        if (index == null) return;
        long start = System.currentTimeMillis();
        List<File> xml = new ArrayList<>();
        for (ResourceLocation location : index.list("Data/XML", "xml")) {
            if (location.tier().editable() && location.isLoose()) continue;
            try {
                xml.add(ResourceCache.extract(location));
            } catch (IOException e) {
                log.warning("Cannot extract " + location.path() + ": " + e.getMessage());
            }
        }
        identifiers.indexBase(xml);
        for (String[] kind : new String[][]{{"Data/Art/Models", "alo"}, {"Data/Scripts", "lua"}}) {
            for (ResourceLocation location : index.list(kind[0], kind[1])) {
                if (location.tier().editable() && location.isLoose()) continue;
                String name = kind[1].equals("lua")
                        ? FilenameUtils.getBaseName(location.fileName()) : location.fileName();
                identifiers.addBase(new IdentifierEntry(name, -1, ResourceCache.fileOf(location)));
            }
        }
        log.info("Indexed %d files of the game and base mods in %dms."
                .formatted(xml.size(), System.currentTimeMillis() - start));
    }

    /**
     * The keys of a localization file or of the command bar's atlas for the index.
     */
    private static Collection<String> binaryKeys(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".mtd")) {
            MegaTextureDirectory directory = megaTextureDirectory;
            boolean own = file.equals(FileUtil.findSubFile(project.data(), "Art", "Textures", "Mt_commandbar.mtd"));
            return own && directory != null && directory.getTextureDirectory() != null
                    ? new ArrayList<>(directory.getTextureDirectory().getKeys()) : List.of();
        }
        DATLanguageCollection texts = datLanguageCollection;
        if (texts == null || !name.startsWith("mastertextfile_")) return List.of();
        String language = name.substring("mastertextfile_".length(), name.length() - ".dat".length());
        return texts.getDAT(language) == null ? List.of() : Arrays.asList(texts.getKeyStrings(language));
    }

    // ------------------------
    // Fast Indexing Methods --
    // ------------------------

    public static List<File> lookupUnitIdentifier(String unitName) {
        return identifiers.files(IdentifierIndex.Kind.UNIT, unitName);
    }

    public static List<File> lookupHardpointIdentifier(String hardpointName) {
        return identifiers.files(IdentifierIndex.Kind.HARDPOINT, hardpointName);
    }

    public static List<File> lookupProjectileIdentifier(String projectileName) {
        return identifiers.files(IdentifierIndex.Kind.PROJECTILE, projectileName);
    }

    public static List<File> lookupFactionIdentifier(String factionName) {
        return identifiers.files(IdentifierIndex.Kind.FACTION, factionName);
    }

    public static List<String> listFactionIdentifiers() {
        return new ArrayList<>(identifiers.all(IdentifierIndex.Kind.FACTION).keySet());
    }

    public static IdentifierIndex getIdentifiers() {
        return identifiers;
    }

    // -------------------------
    // Indexing Documentation --
    // -------------------------

    private static void loadDocumentationProviders(BiConsumer<Integer, Integer> callback) {
        long ms = System.currentTimeMillis();
        XmlDocumentation xml = new XmlDocumentation();
        xml.addLoadingListener(callback);
        xml.indexProjectFiles();
        documentationProviders.put("xml", xml);
        LuaDocumentation lua = new LuaDocumentation();
        lua.addLoadingListener(callback);
        lua.indexProjectFiles();
        documentationProviders.put("lua", lua);
        log.info("Loaded documentation providers (%s) with %d total entries in %dms.".formatted(
                documentationProviders.size(),
                xml.getIndexSize() + lua.getIndexSize(),
                System.currentTimeMillis() - ms
        ));
    }

    private static void updateDocumentationProviders(List<File> filesToUpdate) {
        long ms = System.currentTimeMillis();
        for (AbstractDocumentationProvider provider : documentationProviders.values()) {
            provider.indexFiles(filesToUpdate);
        }
        log.info("Updated documentation providers (%s) in %dms.".formatted(
                documentationProviders.size(),
                System.currentTimeMillis() - ms
        ));
    }

    // ---------
    // Getter --
    // ---------

    /**
     * What the game would load for every path, or {@code null} until the first steps of loading are done.
     */
    public static ResourceIndex getResources() {
        return resources;
    }

    /**
     * The file the game would load for a path below {@code Data}: the project's own one, or one of the game or a base
     * mod, which is extracted from its archive if necessary.
     *
     * @return an existing file, or the place in the project at which it would be
     */
    public static File resolve(String... path) {
        File own = FileUtil.findSubFile(project.data(), path);
        ResourceIndex index = resources;
        if (own.isFile() || index == null) return own;
        ResourceLocation location = index.find("Data/" + String.join("/", path));
        if (location == null) return own;
        try {
            return ResourceCache.extract(location);
        } catch (IOException e) {
            log.error(e);
            return own;
        }
    }

    public static HardpointData getHardpointData() {
        return hardpointData;
    }

    public static GameConstants getGameConstants() {
        return gameConstants;
    }

    public static ProjectileData getProjectileData() {
        return projectileData;
    }

    public static GameObjectFiles getGameObjectFiles() {
        return gameObjectFiles;
    }

    public static DATLanguageCollection getLanguageCollection() {
        return datLanguageCollection;
    }

    public static MegaTextureDirectory getMegaTextureDirectory() {
        return megaTextureDirectory;
    }

    public static AbstractDocumentationProvider getDocsForLanguage(String lang) {
        return documentationProviders.get(lang.toLowerCase());
    }

    public static EaWLuaParser getLuaParser() {
        return luaParser;
    }

    public static Map<String, List<File>> getUnitIdentifier() {
        return identifiers.all(IdentifierIndex.Kind.UNIT);
    }

    // ------------------
    // Loading Methods --
    // ------------------

    public static CompletableFuture<Void> loadProjectileData() {
        return load(PROJECTILES_ID, "load.projectiles",
                () -> projectileData = new ProjectileData(project.workspace()));
    }

    /**
     * Brings the indexes up to date after files or folders of the project were created, changed or deleted.
     */
    public static void updateIndexingData(final List<File> changed) {
        if (changed.isEmpty()) return;
        indexUpdates.submit(() -> {
            try {
                loaded.join();
                // Another archive, or another list of archives, changes what is loaded from where
                if (changed.stream().map(f -> f.getName().toLowerCase(Locale.ROOT))
                        .anyMatch(name -> name.endsWith(".meg") || name.equals("megafiles.xml"))) buildResources();
                else if (resources != null) resources.refresh(changed);
                // A copied folder is reported as a whole
                List<File> files = new ArrayList<>();
                for (File file : changed) {
                    if (file.isDirectory()) files.addAll(FileUtil.listFilesRecursively(file, null));
                    else files.add(file);
                }
                reloadGameData(files);
                if (files.stream().anyMatch(f -> RENDERED_TYPES.contains(
                        FilenameUtils.getExtension(f.getName()).toLowerCase()))) RenderResources.invalidate();
                List<File> indexed = files.stream()
                        .filter(f -> INDEXED_TYPES.contains(FilenameUtils.getExtension(f.getName()).toLowerCase()))
                        .toList();
                if (!indexed.isEmpty()) {
                    identifiers.index(indexed, null);
                    updateDocumentationProviders(indexed);
                }
                for (Consumer<List<File>> listener : filesChangedListeners) listener.accept(files);
            } catch (Exception e) {
                log.error("Failed to update the index for " + changed);
                log.error(e);
            }
        });
    }

    /**
     * Reads parsed game data again if one of its files changed.
     */
    private static void reloadGameData(List<File> files) {
        String workspace = project.workspace();
        Set<String> names = files.stream().map(f -> f.getName().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        if (names.contains("gameobjectfiles.xml")) gameObjectFiles = new GameObjectFiles(workspace);
        if (names.contains("gameconstants.xml")) gameConstants = new GameConstants();
        if (hardpointData == null || names.contains("hardpointdatafiles.xml")
                || containsAny(names, hardpointData.getHardPointFileNames())) {
            HardpointData data = new HardpointData(workspace);
            data.getData();
            hardpointData = data;
        }
        List<String> projectiles = SettingsManager.getInstance().getProject(ProjectSettings.class)
                .getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
        if (projectileData == null || projectiles != null && containsAny(names, projectiles)) {
            projectileData = new ProjectileData(workspace);
        }
    }

    private static boolean containsAny(Set<String> names, List<String> paths) {
        return paths.stream().anyMatch(p -> names.contains(FilenameUtils.getName(p).toLowerCase(Locale.ROOT)));
    }
}
