package org.rawedit.unitseditor.unit;

import javafx.scene.control.Alert;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;

public class UnitParser {

    private static final Logger log = Logger.getClientInstance();

    public static Unit parseUnit(File unitPath, int index) {
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(unitPath);
            Node rootChild = Unit.getRoot(xml);
            ArrayList<Integer> tagIndex = Unit.getValidChildCount(rootChild.getChildNodes());
            Unit openedUnit = new Unit(xml, tagIndex.get(index));
            try {
                if (!openedUnit.isTrueFormat()) {
                    // Error if Unit Loading fails
                    String cause = "Caused by \"" + openedUnit.getCause() + "\" in line "
                            + openedUnit.getErrorLine() + " after Root "
                            + openedUnit.body.getNodeName();
                    String result = "Error " + openedUnit.getPossibleError()
                            + " while processing " + openedUnit.getLastProcessedTag();
                    String error = "<html><p>Error while loading Unit: "
                            + openedUnit.getPossibleError() + " in "
                            + openedUnit.getLastProcessedTag() + "</p><p><b>Details:</b></p>"
                            + "<p>" + result + "</p><p>" + cause + "</p></html>";
                    JLabel errorLabel = new JLabel(error);
                    JOptionPane.showMessageDialog(null, errorLabel, "Error",
                            JOptionPane.ERROR_MESSAGE);
                    return null;
                }
            } catch (Exception e) {
                // Error if Unit Loading fails
                String error = "Error while loading Unit: " + e.getMessage();
                log.error(e);
                JOptionPane.showMessageDialog(null, error, "Critical Error",
                        JOptionPane.ERROR_MESSAGE);
                return null;
            }
            log.message("Finished Init");
            // In Case of an Error inform the User
            if (!openedUnit.isTrueFormat()) {
                // TODO: Extract Real message from old units editor: dialogErrorLoadingUnitContent, dialogErrorLoadingUnitTitle
                new DialogBuilder()
                        .setAlertType(Alert.AlertType.WARNING)
                        .setTitle("Unit Error")
                        .setHeaderText("Error Loading Unit Content")
                        .setContentText("Could not load unit content")
                        .build()
                        .showAndWait();
                return null;
            }
            return openedUnit;
        } catch (Exception e) {
            log.error(e);
            return null;
        }
    }

    public static Unit[] parseUnits(File unitPath) {
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(unitPath);
            Node rootChild = Unit.getRoot(xml);
            ArrayList<Integer> tagIndex = Unit.getValidChildCount(rootChild.getChildNodes());
            Unit[] units = new Unit[tagIndex.size()];
            for (int i = 0; i < tagIndex.size(); i++) {
                units[i] = parseUnit(unitPath, i);
            }
            return units;
        } catch (Exception e) {
            log.error(e);
        }
        return null;
    }

    public static SpaceUnit parseSpaceUnit(File unitPath, int index) {
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(unitPath);
            Node rootChild = Unit.getRoot(xml);
            ArrayList<Integer> tagIndex = Unit.getValidChildCount(rootChild.getChildNodes());
            SpaceUnit openedUnit = new SpaceUnit(xml, tagIndex.get(index));
            try {
                if (!openedUnit.isTrueFormat()) {
                    // Error if Unit Loading fails
                    String cause = "Caused by \"" + openedUnit.getCause() + "\" in line "
                            + openedUnit.getErrorLine() + " after Root "
                            + openedUnit.body.getNodeName();
                    String result = "Error " + openedUnit.getPossibleError()
                            + " while processing " + openedUnit.getLastProcessedTag();
                    String error = "<html><p>Error while loading Unit: "
                            + openedUnit.getPossibleError() + " in "
                            + openedUnit.getLastProcessedTag() + "</p><p><b>Details:</b></p>"
                            + "<p>" + result + "</p><p>" + cause + "</p></html>";
                    JLabel errorLabel = new JLabel(error);
                    JOptionPane.showMessageDialog(null, errorLabel, "Error",
                            JOptionPane.ERROR_MESSAGE);
                    return null;
                }
            } catch (Exception e) {
                // Error if Unit Loading fails
                String error = "Error while loading Unit: " + e.getMessage();
                log.error(e);
                JOptionPane.showMessageDialog(null, error, "Critical Error",
                        JOptionPane.ERROR_MESSAGE);
                return null;
            }
            log.message("Finished Init");
            // In Case of an Error inform the User
            if (!openedUnit.isTrueFormat()) {
                // TODO: Extract Real message from old units editor: dialogErrorLoadingUnitContent, dialogErrorLoadingUnitTitle
                new DialogBuilder()
                        .setAlertType(Alert.AlertType.WARNING)
                        .setTitle("Unit Error")
                        .setHeaderText("Error Loading Unit Content")
                        .setContentText("Could not load unit content")
                        .build()
                        .showAndWait();
                return null;
            }
            return openedUnit;
        } catch (Exception e) {
            log.error(e);
            return null;
        }
    }

    public static SpaceUnit[] parseSpaceUnits(File unitPath) {
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(unitPath);
            Node rootChild = Unit.getRoot(xml);
            ArrayList<Integer> tagIndex = Unit.getValidChildCount(rootChild.getChildNodes());
            SpaceUnit[] units = new SpaceUnit[tagIndex.size()];
            for (int i = 0; i < tagIndex.size(); i++) {
                units[i] = parseSpaceUnit(unitPath, i);
            }
            return units;
        } catch (Exception e) {
            log.error(e);
        }
        return null;
    }

}
