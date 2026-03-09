package org.rawedit.unitseditor;

import javafx.application.Platform;
import org.apache.commons.io.FilenameUtils;
import org.apache.tika.Tika;
import org.rawedit.ai.rag.KnowledgeBase;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.data.IdentifierEntry;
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
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.unit.UnitType;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.rawedit.unitseditor.util.file.FileWatcher;
import org.xml.sax.Attributes;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class Instance {

    private static final Logger log = Logger.getClientInstance();

    private static final String HARDPOINTS_ID = "HARDPOINTS";
    private static final String GAME_CONSTANTS_ID = "GAME_CONSTANTS";
    private static final String PROJECTILES_ID = "PROJECTILES";
    private static final String GAME_OBJECTS_ID = "GAME_OBJECTS";
    private static final String LOCALIZATION_ID = "LOCALIZATION";
    private static final String MEGA_TEXTURE_ID = "MEGA_TEXTURE";
    private static final String INDEXING_ID = "INDEXING";
    private static final String INDEX_UPDATE_ID = "INDEX_UPDATE";
    private static final String LOAD_KNOWLEDGE_BASE = "LOAD_KNOWLEDGE_BASE";

    private static final String[] DOCS_XML = {
            "org/rawedit/unitseditor/docs/eaw-xml-doc.xml",
            "org/rawedit/unitseditor/docs/eaw-xml-experimental.xml"
    };
    private static final String[] DOCS_LUA = {
            "org/rawedit/unitseditor/docs/eaw-lua-doc.xml"
    };

    private static final List<String> FILETYPES_IGNORE_CASE = List.of(
            "alo",
            "lua"
    );

    private static final List<BiConsumer<File, EditorDestination<?>>> openEditorListeners = new ArrayList<>();
    private static final List<BiConsumer<File, String>> forceOpenEditorListeners = new ArrayList<>();
    private static final List<Consumer<Boolean>> closeSidePanelListeners = new ArrayList<>();
    private static final Map<String, AbstractDocumentationProvider> documentationProviders = new HashMap<>();

    private static volatile Map<File, Map<String, List<IdentifierEntry>>> identifierEntries = new HashMap<>();
    private static final Map<String, List<File>> unitIdentifierEntries = new HashMap<>();
    private static final Map<String, List<File>> hardpointIdentifierEntries = new HashMap<>();
    private static final Map<String, List<File>> projectileIdentifierEntries = new HashMap<>();
    private static final Map<String, List<File>> factionIdentifierEntries = new HashMap<>();

    public static final Tika tika = new Tika();
    public static final Path knowledge = Path.of(System.getProperty("user.home"), ".ue", "copilot", "knowledge");
    public static final Path knowledgeIndex = Path.of(System.getProperty("user.home"), ".ue", "copilot", "index");

    public static Project project;
    public static FileWatcher fileWatcher;

    private static HardpointData hardpointData;
    private static GameConstants gameConstants;
    private static ProjectileData projectileData;
    private static GameObjectFiles gameObjectFiles;
    private static DATLanguageCollection datLanguageCollection;
    private static MegaTextureDirectory megaTextureDirectory;
    private static KnowledgeBase knowledgeBase;

    private static EaWLuaParser luaParser = new EaWLuaParser();

    private static CountDownLatch indexingLatch = new CountDownLatch(6);

    public static void loadResources() {
        if (project == null || project.path().isEmpty()) {
            throw new IllegalStateException("No project loaded.");
        }
        loadHardpointData();
        loadGameConstants();
        loadProjectileData();
        loadGameObjectFiles();
        loadLocalizationFiles();
        loadMegaTextureData();
        loadIndexingData();
    }

    public static void initFileWatcher() {
        fileWatcher.addListener(Instance::onFileChanged);
        fileWatcher.start();
    }

    private static void onFileChanged(Map<Path, Set<WatchEvent.Kind<?>>> changedPaths) {
        List<File> changedFiles = changedPaths.keySet().stream()
                .map(p -> new File(p.toString()))
                .toList();
        updateIndexingData(changedFiles);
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
     * @param line   The line to navigate to (0-based). Use -1 to ignore.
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
        for (BiConsumer<File, EditorDestination<?>> listener : openEditorListeners) {
            listener.accept(file, EditorDestination.of(position));
        }
    }

    public static void openEditor(File file, Object destinationObj) {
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
        if (queryAllFiles) {
            files.addAll(FileUtil.listFilesRecursively(xml, "xml"));
        } else {
            SettingsManager manager = SettingsManager.getInstance();
            ProjectSettings settings = manager.getProject(ProjectSettings.class);
            files.addAll(gameObjectFiles.getGameObjectFiles());
            for (String path : hardpointData.getHardPointFileNames()) {
                files.add(FileUtil.findSubFile(xml, path.split("/")));
            }
            List<String> projectileFiles = settings.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
            for (String path : projectileFiles) {
                files.add(FileUtil.findSubFile(xml, path.split("/")));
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
                    for (String lang : datLanguageCollection.getLanguages()) {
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
                if (!file.exists()) {
                    continue;
                }
                results.addAll(lookUpIdentifier(identifier, file));
            }
        }

        return results;
    }

    private static List<IdentifierEntry> lookUpIdentifier(String identifier, File file) {
        long ms = System.currentTimeMillis();
        boolean careAboutCase = shouldFileTypeCareAboutCase(FilenameUtils.getExtension(file.getAbsolutePath()));
        Map<String, List<IdentifierEntry>> byFile = identifierEntries.get(file);
        if (byFile != null) {
            List<IdentifierEntry> found = byFile.get(careAboutCase ? identifier : identifier.toLowerCase());
            if (found != null) return found;
        }
        log.debug(
                "Lookup for identifier '" + identifier + "' in file took " + (System.currentTimeMillis() - ms) + "ms.");
        return new ArrayList<>();
    }

    private static void updateIdentifierEntries(List<File> filesToUpdate, BiConsumer<Integer, Integer> callback) {
        // Remove old entries
        for (File file : filesToUpdate) {
            identifierEntries.remove(file);
            for (String key : unitIdentifierEntries.keySet()) {
                unitIdentifierEntries.get(key).remove(file);
            }
            for (String key : hardpointIdentifierEntries.keySet()) {
                hardpointIdentifierEntries.get(key).remove(file);
            }
            for (String key : projectileIdentifierEntries.keySet()) {
                projectileIdentifierEntries.get(key).remove(file);
            }
            for (String key : factionIdentifierEntries.keySet()) {
                factionIdentifierEntries.get(key).remove(file);
            }
        }
        // Load new entries
        ArrayList<IdentifierEntry> newEntries = loadIdentifierEntries(filesToUpdate, callback);
        // Add new entries
        for (IdentifierEntry e : newEntries) {
            File f = e.file();
            Map<String, List<IdentifierEntry>> byFile = identifierEntries.computeIfAbsent(f, k -> new HashMap<>());
            byFile.computeIfAbsent(e.query(), q -> new ArrayList<>()).add(e);
        }
    }

    private static ArrayList<IdentifierEntry> loadIdentifierEntries(List<File> filesToIndex,
                                                                    BiConsumer<Integer, Integer> callback) {
        long ms = System.currentTimeMillis();
        ArrayList<IdentifierEntry> entries = new ArrayList<>();

        for (int i = 0; i < filesToIndex.size(); i++) {
            File file = filesToIndex.get(i);
            if (callback != null) callback.accept(i + 1, filesToIndex.size());
            if (!file.exists()) {
                continue;
            }
            String extension = FilenameUtils.getExtension(file.getAbsolutePath()).toLowerCase();
            if (extension.equalsIgnoreCase("xml")) {
                try {
                    SAXParserFactory factory = SAXParserFactory.newInstance();
                    factory.setNamespaceAware(true);
                    SAXParser parser = factory.newSAXParser();

                    DefaultHandler handler = new DefaultHandler() {
                        private Locator locator;

                        @Override
                        public void setDocumentLocator(Locator locator) {
                            this.locator = locator;
                        }

                        @Override
                        public void startElement(String uri, String localName, String qName, Attributes attributes) {
                            String name = attributes.getValue("Name");
                            if (name != null) {
                                // Add Identifier to global entries
                                int line = locator != null ? locator.getLineNumber() : -1;
                                entries.add(new IdentifierEntry(name, line, file, shouldFileTypeCareAboutCase("xml")));
                                // Add Unit Name identifier to unit identifier for faster lookups
                                if (UnitType.isType(localName)) {
                                    if (unitIdentifierEntries.containsKey(name)) {
                                        unitIdentifierEntries.get(name).add(file);
                                    } else {
                                        List<File> fileList = new ArrayList<>();
                                        fileList.add(file);
                                        unitIdentifierEntries.put(name, fileList);
                                    }
                                } else if (localName.equalsIgnoreCase(Tags.HARDPOINT)) {
                                    // Add hardpoint identifiers to hardpoint identifier for faster lookups
                                    if (hardpointIdentifierEntries.containsKey(name)) {
                                        hardpointIdentifierEntries.get(name).add(file);
                                    } else {
                                        List<File> fileList = new ArrayList<>();
                                        fileList.add(file);
                                        hardpointIdentifierEntries.put(name, fileList);
                                    }
                                } else if (localName.equalsIgnoreCase(Tags.PROJECTILE)) {
                                    // Add projectile identifiers to projectile identifier for faster lookups
                                    if (projectileIdentifierEntries.containsKey(name)) {
                                        projectileIdentifierEntries.get(name).add(file);
                                    } else {
                                        List<File> fileList = new ArrayList<>();
                                        fileList.add(file);
                                        projectileIdentifierEntries.put(name, fileList);
                                    }
                                } else if (localName.equalsIgnoreCase(Tags.FACTION)) {
                                    // Add faction identifiers to faction identifier for faster lookups
                                    if (factionIdentifierEntries.containsKey(name)) {
                                        factionIdentifierEntries.get(name).add(file);
                                    } else {
                                        List<File> fileList = new ArrayList<>();
                                        fileList.add(file);
                                        factionIdentifierEntries.put(name, fileList);
                                    }
                                }
                            }
                        }
                    };

                    parser.parse(file, handler);
                } catch (ParserConfigurationException | IOException | SAXException e) {
                    log.error("Failed to parse XML file: " + file.getAbsolutePath());
                    log.error(e);
                }
            } else if (extension.equalsIgnoreCase("alo")) {
                entries.add(new IdentifierEntry(file.getName(), -1, file, shouldFileTypeCareAboutCase("alo")));
            } else if (extension.equalsIgnoreCase("mtd")) {
                for (String key : megaTextureDirectory.getTextureDirectory().getKeys()) {
                    entries.add(new IdentifierEntry(key, -1, file, shouldFileTypeCareAboutCase("mtd")));
                }
            } else if (extension.equalsIgnoreCase("dat") && file.getName().startsWith("mastertextfile")) {
                for (String lang : datLanguageCollection.getLanguages()) {
                    String name = file.getName().replace(".dat", "");
                    String[] parts = name.split("_", 2);
                    String suffix = parts[parts.length - 1];
                    if (suffix.equalsIgnoreCase(lang)) {
                        for (DATKeyRecord record : datLanguageCollection.getKeys(lang)) {
                            entries.add(new IdentifierEntry(record.key, -1, file, shouldFileTypeCareAboutCase("dat")));
                        }
                        break;
                    }
                }
            } else if (extension.equalsIgnoreCase("lua")) {
                String name = file.getName()
                        .replace(".%s".formatted(FilenameUtils.getExtension(file.getAbsolutePath())), "");
                entries.add(new IdentifierEntry(
                        name,
                        -1, file, shouldFileTypeCareAboutCase("lua")
                ));
            }
        }

        log.info("Indexing took " + (System.currentTimeMillis() - ms) + "ms for " + entries.size() + " entries.");
        return entries;
    }

    private static ArrayList<IdentifierEntry> loadIdentifierEntries(BiConsumer<Integer, Integer> callback) {
        ArrayList<File> filesToIndex = new ArrayList<>();
        // XML
        filesToIndex.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(project.data(), "XML"), "xml"));
        // Models
        filesToIndex.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(project.data(), "Art", "Models"),
                "alo"));
        // Mega Texture Directory
        filesToIndex.add(FileUtil.findSubFile(project.data(), "Art", "Textures", "Mt_commandbar.mtd"));
        // Language Files
        filesToIndex.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(project.data(), "Text"), "dat"));
        // LUA Scripts
        filesToIndex.addAll(FileUtil.listFilesRecursively(FileUtil.findSubFile(project.data(), "Scripts"), "lua"));

        return loadIdentifierEntries(filesToIndex, callback);
    }

    private static void buildIdentifierIndex(List<IdentifierEntry> entries) {
        Map<File, Map<String, List<IdentifierEntry>>> idx = new HashMap<>();
        for (IdentifierEntry e : entries) {
            File f = e.file();
            Map<String, List<IdentifierEntry>> byFile = idx.computeIfAbsent(f, k -> new HashMap<>());
            byFile.computeIfAbsent(e.query(), q -> new ArrayList<>()).add(e);
        }
        identifierEntries.clear();
        identifierEntries = idx;
    }

    // ------------------------
    // Fast Indexing Methods --
    // ------------------------

    public static List<File> lookupUnitIdentifier(String unitName) {
        return unitIdentifierEntries.getOrDefault(unitName, Collections.emptyList());
    }

    public static List<File> lookupHardpointIdentifier(String hardpointName) {
        return hardpointIdentifierEntries.getOrDefault(hardpointName, Collections.emptyList());
    }

    public static List<File> lookupProjectileIdentifier(String hardpointName) {
        return projectileIdentifierEntries.getOrDefault(hardpointName, Collections.emptyList());
    }

    public static List<File> lookupFactionIdentifier(String hardpointName) {
        return factionIdentifierEntries.getOrDefault(hardpointName, Collections.emptyList());
    }

    public static List<String> listFactionIdentifiers() {
        return new ArrayList<>(factionIdentifierEntries.keySet());
    }

    // -------------------------
    // Indexing Documentation --
    // -------------------------

    private static void loadDocumentationProviders(BiConsumer<Integer, Integer> callback) {
        long ms = System.currentTimeMillis();
        XmlDocumentation xml = new XmlDocumentation();
        xml.addLoadingListener(callback);
        xml.indexProjectFiles();
        for (String docUrl : DOCS_XML) {
            try {
                xml.addSource(new File(Instance.class.getClassLoader().getResource(docUrl).toURI()));
            } catch (URISyntaxException e) {
                log.error("Failed to load XML documentation source.");
                log.error(e);
            }
        }
        documentationProviders.put("xml", xml);
        LuaDocumentation lua = new LuaDocumentation();
        lua.addLoadingListener(callback);
        lua.indexProjectFiles();
        for (String docUrl : DOCS_LUA) {
            try {
                lua.addSource(new File(Instance.class.getClassLoader().getResource(docUrl).toURI()));
            } catch (URISyntaxException e) {
                log.error("Failed to load Lua documentation source.");
                log.error(e);
            }
        }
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

    public static KnowledgeBase getKnowledgeBase() {
        return knowledgeBase;
    }

    public static Map<String, List<File>> getUnitIdentifier() {
        return unitIdentifierEntries;
    }

    // ------------------
    // Loading Methods --
    // ------------------

    private static void loadHardpointData() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(HARDPOINTS_ID, "Loading Hardpoint Data...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            hardpointData = new HardpointData(project.workspace());
            hardpointData.getData();
            indexingLatch.countDown();
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(HARDPOINTS_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadGameConstants() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(GAME_CONSTANTS_ID, "Loading Game Constants...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            gameConstants = new GameConstants(project.workspace());
            indexingLatch.countDown();
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(GAME_CONSTANTS_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    public static void loadProjectileData() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(PROJECTILES_ID, "Loading Projectiles...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            projectileData = new ProjectileData(project.workspace());
            indexingLatch.countDown();
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(PROJECTILES_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadGameObjectFiles() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(GAME_OBJECTS_ID, "Loading GameObject Files...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            gameObjectFiles = new GameObjectFiles(project.workspace());
            indexingLatch.countDown();
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(GAME_OBJECTS_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadLocalizationFiles() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(LOCALIZATION_ID, "Loading DAT...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            datLanguageCollection = new DATLanguageCollection(project.workspace());
            indexingLatch.countDown();
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(LOCALIZATION_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadMegaTextureData() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(MEGA_TEXTURE_ID, "Loading MTD...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            megaTextureDirectory = new MegaTextureDirectory(project.workspace());
            indexingLatch.countDown();
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(MEGA_TEXTURE_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    public static void loadIndexingData() {
        Thread waiting = new Thread(() -> {
            try {
                indexingLatch.await();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            Platform.runLater(() -> {
                ProgressNotification notification = ProgressNotificationManager.getInstance()
                        .createNotification(INDEXING_ID, "Indexing...");
                notification.setIndeterminate(true);

                Thread loadThread = new Thread(() -> {
                    ArrayList<IdentifierEntry> entries = loadIdentifierEntries(
                            (current, total) -> Platform.runLater(() -> {
                                notification.setMessage("Indexing File (%d/%d)".formatted(current, total));
                                notification.setProgress((double) current / total);
                            })
                    );
                    buildIdentifierIndex(entries);

                    // Also index documentation now that files are available
                    loadDocumentationProviders(
                            (current, total) -> Platform.runLater(() -> {
                                notification.setMessage("Indexing File (%d/%d)".formatted(current, total));
                                notification.setProgress((double) current / total);
                            })
                    );

                    Platform.runLater(() -> {
                        notification.setCompleted(true);
                        ProgressNotificationManager.getInstance().removeNotification(INDEXING_ID);
                    });
                });
                loadThread.setDaemon(true);
                loadThread.start();
            });
        }, "Index waiting thread");
        waiting.setDaemon(true);
        waiting.start();
    }

    public static void updateIndexingData(final List<File> filesToUpdate) {
        Thread waiting = new Thread(() -> {
            try {
                indexingLatch.await();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            Platform.runLater(() -> {
                ProgressNotification notification = ProgressNotificationManager.getInstance()
                        .createNotification(INDEX_UPDATE_ID, "Indexing...");
                notification.setIndeterminate(true);

                Thread loadThread = new Thread(() -> {
                    try {
                        // Update identifier entries
                        updateIdentifierEntries(
                                filesToUpdate,
                                (current, total) -> Platform.runLater(() -> {
                                    notification.setMessage("Indexing File (%d/%d)".formatted(current, total));
                                    notification.setProgress((double) current / total);
                                })
                        );
                        // Also update documentation
                        updateDocumentationProviders(filesToUpdate);
                    } catch (Exception e) {
                        log.error("Failed to update index. Trying again in 1s...");
                        log.error(e);
                        try {
                            Thread.sleep(1000);
                        } catch (InterruptedException ex) {
                            log.error(ex);
                        }
                        updateIndexingData(filesToUpdate);
                    }

                    Platform.runLater(() -> {
                        notification.setCompleted(true);
                        ProgressNotificationManager.getInstance().removeNotification(INDEX_UPDATE_ID);
                    });
                });
                loadThread.setDaemon(true);
                loadThread.start();
            });
        }, "Index waiting thread");
        waiting.setDaemon(true);
        waiting.start();
    }

    public static void loadKnowledgeBase() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(LOAD_KNOWLEDGE_BASE, "Indexing Knowledge...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            if (knowledgeBase == null)
                knowledgeBase = new KnowledgeBase(Instance.knowledge, Instance.knowledgeIndex);
            try {
                knowledgeBase.initialize();
            } catch (Exception e) {
                log.error("Error during knowledge base initialization");
                log.error(e);
            }
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(LOAD_KNOWLEDGE_BASE);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    // -----------------
    // Private Helper --
    // -----------------

    private static boolean shouldFileTypeCareAboutCase(String extension) {
        extension = extension.toLowerCase();
        return !FILETYPES_IGNORE_CASE.contains(extension);
    }
}
