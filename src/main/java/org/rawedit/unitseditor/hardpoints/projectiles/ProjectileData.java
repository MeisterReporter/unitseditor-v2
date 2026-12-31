package org.rawedit.unitseditor.hardpoints.projectiles;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.FileChooser;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.regex.Pattern;

@SuppressWarnings({"unused"})
public class ProjectileData {

    public static final Logger log = Logger.getClientInstance();

    private static final Pattern PROJECTILE_ELEMENT = Pattern.compile("<Projectile\\s", Pattern.CASE_INSENSITIVE);

    private final ArrayList<Document> projectiles = new ArrayList<>();
    private final ArrayList<String> allProjectileNames = new ArrayList<>();

    private final SettingsManager settingsManager = SettingsManager.getInstance();

    private File xmlDir;

    public ProjectileData(String workspace) {
        if (workspace != null) {
            File workspaceDir = new File(workspace);
            xmlDir = FileUtil.findSubFile(workspaceDir, "XML");
            if (!xmlDir.exists()) {
                log.warning(xmlDir.getAbsolutePath() + " does not exist");
                return;
            }
            List<String> files = settingsManager.getProject(ProjectSettings.class)
                    .getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
            if (files != null) load(files);
            // Nothing chosen yet, or the chosen files are gone: search instead of asking in the middle of loading
            if (projectiles.isEmpty()) load(detectFiles());
        } else {
            log.info("Workspace is null");
        }
    }

    public boolean changeFile() {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/dialogs",
                Language.getLocale(), getClass().getClassLoader());
        ProjectSettings settings = settingsManager.getProject(ProjectSettings.class);
        FileChooser chooser = new FileChooser();
        chooser.setTitle(bundle.getString("projectile_data.choose_projectile_files"));
        chooser.setInitialDirectory(xmlDir);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Empire at War XMLs (.xml)", "*.xml"));
        List<File> files = chooser.showOpenMultipleDialog(null);
        if (files != null) {
            List<String> pFiles = new ArrayList<>();
            for (File pFile : files) {
                if (!pFile.exists()) {
                    Alert alert = new DialogBuilder()
                            .setAlertType(Alert.AlertType.ERROR)
                            .setTitle(bundle.getString("projectile_data.no_file.title"))
                            .setHeaderText(bundle.getString("projectile_data.no_file.header"))
                            .setContentText(
                                    bundle.getString("projectile_data.no_file.content")
                                            .formatted(pFile.getAbsolutePath())
                            )
                            .build();
                    alert.getButtonTypes().clear();
                    alert.getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
                    Optional<ButtonType> result = alert.showAndWait();
                    if (result.isPresent() && result.get() == ButtonType.OK) {
                        return changeFile();
                    }
                }
                try {
                    if (!pFile.toPath().toRealPath().toString().toLowerCase()
                            .startsWith(xmlDir.toPath().toRealPath().toString().toLowerCase())) {
                        Alert alert = new DialogBuilder()
                                .setAlertType(Alert.AlertType.ERROR)
                                .setTitle(bundle.getString("projectile_data.not_relative.title"))
                                .setHeaderText(bundle.getString("projectile_data.not_relative.header"))
                                .setContentText(
                                        bundle.getString("projectile_data.not_relative.content")
                                                .formatted(pFile.getAbsolutePath())
                                )
                                .build();
                        alert.getButtonTypes().clear();
                        alert.getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
                        Optional<ButtonType> result = alert.showAndWait();
                        if (result.isPresent() && result.get() == ButtonType.OK) {
                            return changeFile();
                        }
                    }
                    String relPath = pFile.toPath().toRealPath().toString()
                            .substring(xmlDir.toPath().toRealPath().toString().length() + 1);
                    pFiles.add(relPath);
                    log.debug("Projectiles: " + relPath);
                } catch (IOException e) {
                    log.error(e);
                }
            }
            settings.set(ProjectSettings.KEY_PROJECTILE_FILES, pFiles);
            settings.save();
            return true;
        } else {
            Alert alert = new DialogBuilder()
                    .setAlertType(Alert.AlertType.ERROR)
                    .setTitle(bundle.getString("projectile_data.nothing_selected.title"))
                    .setHeaderText(bundle.getString("projectile_data.nothing_selected.header"))
                    .setContentText(bundle.getString("projectile_data.nothing_selected.content"))
                    .build();
            alert.showAndWait();
        }
        return false;
    }

    private void load(List<String> files) {
        for (String fileName : files) {
            File file = FileUtil.findSubFile(xmlDir, fileName);
            if (!file.isFile()) {
                log.info("Projectile file is not part of the mod: " + fileName);
                continue;
            }
            try {
                Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(org.rawedit.unitseditor.util.file.TextFile.xml(file));
                projectiles.add(document);
                if (!validateFile(document)) {
                    log.warning("%s contains more than projectiles.".formatted(fileName));
                }
            } catch (Exception e) {
                log.error("Cannot read projectile file: " + fileName);
                log.error(e);
            }
        }
    }

    /**
     * Finds the files that define projectiles.
     *
     * @return paths relative to the XML folder
     */
    private List<String> detectFiles() {
        List<String> result = new ArrayList<>();
        for (File file : FileUtil.listFilesRecursively(xmlDir, "xml")) {
            try {
                String text = Files.readString(file.toPath(), StandardCharsets.ISO_8859_1);
                if (PROJECTILE_ELEMENT.matcher(text).find()) {
                    result.add(xmlDir.toPath().relativize(file.toPath()).toString().replace('\\', '/'));
                }
            } catch (IOException e) {
                log.warning("Cannot read " + file + ": " + e.getMessage());
            }
        }
        log.info("Detected projectile files: " + result);
        return result;
    }

    private boolean validateFile(Document file) {
        Node root = file.getDocumentElement();
        NodeList childs = root.getChildNodes();
        boolean error = false;
        for (int i = 0; i < childs.getLength(); i++) {
            if (childs.item(i).getNodeName().equalsIgnoreCase(Tags.PROJECTILE)) {
                Node name = childs.item(i).getAttributes().getNamedItem("Name");
                if (name != null) allProjectileNames.add(name.getNodeValue());
            } else if (childs.item(i).getNodeType() != Node.COMMENT_NODE && childs.item(i)
                    .getNodeType() != Node.TEXT_NODE) {
                error = true;
            }
        }
        return !error;
    }

    public Node loadProjectileNodeByName(String name) {
        log.debug("Searching projectile node " + name);
        for (Document projectileFile : projectiles) {
            Node root = projectileFile.getDocumentElement();
            NodeList childs = root.getChildNodes();
            for (int j = 0; j < childs.getLength(); j++) {
                Node child = childs.item(j);
                if (child.getNodeName().equalsIgnoreCase(Tags.PROJECTILE)) {
                    Node attribute = child.getAttributes().getNamedItem("Name");
                    if (attribute != null && attribute.getTextContent().equalsIgnoreCase(name))
                        return child;
                }
            }
        }
        log.debug("No Projectile Node Found with name " + name);
        return null;
    }

    public Projectile loadProjectileByName(String name, ArrayList<DisplayableProblem> problems) {
        log.debug("Searching projectile " + name);
        if (loadProjectileNodeByName(name) == null) {
            log.debug("No Projectile Found with name " + name);
            if (problems != null) {
                problems.add(new DisplayableProblem("problem", "No Projectile Found with name " + name));
            }
            return null;
        }
        return new Projectile(loadProjectileNodeByName(name));
    }

    public ArrayList<String> getAllProjectileNames() {
        allProjectileNames.clear();
        for (Document doc : projectiles) {
            validateFile(doc);
        }
        return allProjectileNames;
    }
}
