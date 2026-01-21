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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;

@SuppressWarnings({"unused"})
public class ProjectileData {

    public static final Logger log = Logger.getClientInstance();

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
            ProjectSettings settings = settingsManager.getProject(ProjectSettings.class);
            List<String> list = settings.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
            // Load projectile files from settings
            if (list != null
                    && !list.isEmpty()) {
                setFile(list);
            } else {
                changeFile();
            }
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

    private void setFile(List<String> files) {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/dialogs",
                Language.getLocale(), getClass().getClassLoader());
        log.debug("Projectile Files to Set " + files);
        for (String fileName : files) {
            File projectileFile = new File(xmlDir.getAbsolutePath() + "/" + fileName);
            try {
                if (projectileFile.exists()) {
                    DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
                    Document parsedFile = documentBuilder.parse(projectileFile);
                    projectiles.add(parsedFile);
                    if (validateFile(parsedFile)) {
                        ProjectSettings settings = settingsManager.getProject(ProjectSettings.class);
                        List<String> list = settings.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
                        // Save to settings if required
                        if (list == null || list.isEmpty() || !list.equals(files)) {
                            settings.set(ProjectSettings.KEY_PROJECTILE_FILES, files);
                            log.debug("Refreshed Settings");
                            log.debug("Projectile Files: " + settings.getList(ProjectSettings.KEY_PROJECTILE_FILES,
                                    String.class));
                        } else {
                            log.debug("No Update for the Projectile file needed");
                            log.debug("Projectile Files: " + list);
                        }
                    } else {
                        log.error("Projectile file is not valid!");
                        Alert alert = new DialogBuilder()
                                .setAlertType(Alert.AlertType.ERROR)
                                .setTitle(bundle.getString("projectile_data.invalid_file.title"))
                                .setHeaderText(bundle.getString("projectile_data.invalid_file.header"))
                                .setContentText(
                                        bundle.getString("projectile_data.invalid_file.content")
                                                .formatted(fileName)
                                )
                                .build();
                        alert.getButtonTypes().clear();
                        alert.getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
                        Optional<ButtonType> result = alert.showAndWait();
                        if (result.isPresent() && result.get() == ButtonType.OK) {
                            changeFile();
                            return;
                        }
                    }
                } else {
                    log.error("Projectile file could not be found!");
                    Alert alert = new DialogBuilder()
                            .setAlertType(Alert.AlertType.ERROR)
                            .setTitle(bundle.getString("projectile_data.no_file.title"))
                            .setHeaderText(bundle.getString("projectile_data.no_file.header"))
                            .setContentText(
                                    bundle.getString("projectile_data.no_file.content")
                                            .formatted(fileName)
                            )
                            .build();
                    alert.getButtonTypes().clear();
                    alert.getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
                    Optional<ButtonType> result = alert.showAndWait();
                    if (result.isPresent() && result.get() == ButtonType.OK) {
                        changeFile();
                        return;
                    }
                }
            } catch (Exception e) {
                log.error(e);
            }
        }
    }

    private boolean validateFile(Document file) {
        Node root = file.getFirstChild();
        NodeList childs = root.getChildNodes();
        boolean error = false;
        for (int i = 0; i < childs.getLength(); i++) {
            if (childs.item(i).getNodeName().equalsIgnoreCase(Tags.PROJECTILE)) {
                String projectileName = childs.item(i).getAttributes().getNamedItem("Name").getNodeValue();
                allProjectileNames.add(projectileName);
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
            Node root = projectileFile.getFirstChild();
            NodeList childs = root.getChildNodes();
            for (int j = 0; j < childs.getLength(); j++) {
                Node child = childs.item(j);
                if (child.getNodeName().equalsIgnoreCase(Tags.PROJECTILE)) {
                    String attributeContent = child.getAttributes().getNamedItem("Name").getTextContent();
                    if (attributeContent.equalsIgnoreCase(name))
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
