package org.rawedit.unitseditor.global.projectilelinks;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.LangClass;
import org.rawedit.unitseditor.global.OldSettings;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.Hardpoint;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.util.StringUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.util.ArrayList;
import java.util.Scanner;

public class ProjectileLinkManager {

    private static final Logger log = Logger.getClientInstance();

    public static ArrayList<ArrayList<ProjectileLink>> links = new ArrayList<>();
    public static ArrayList<ArrayList<String>> projectiles = new ArrayList<>();

    public ArrayList<ProjectileLink> tooltipLinks = new ArrayList<>();
    public ArrayList<ProjectileLink> soundLinks = new ArrayList<>();
    public ArrayList<String> tooltipProjectiles = new ArrayList<>();
    public ArrayList<String> soundProjectiles = new ArrayList<>();

    public ProjectileLinkManager() {
        // TODO: Replace OldSettings with ProjectSettings
        File autoTooltip = new File(OldSettings.getProperty(OldSettings.PATH_TO_PROJECTILE_AUTO_TEXT_TOOLTIP));
        File autoSound = new File(OldSettings.getProperty(OldSettings.PATH_TO_PROJECTILE_AUTO_SOUND));
        if (!autoTooltip.exists()) {
            OldSettings.writeSettings(OldSettings.PATH_TO_PROJECTILE_AUTO_TEXT_TOOLTIP,
                    ProjectileLinkManager.requestPathToFile("Select Path to Auto Assign Hardpoint Tooltip"));
        }
        if (!autoSound.exists()) {
            OldSettings.writeSettings(OldSettings.PATH_TO_PROJECTILE_AUTO_SOUND,
                    ProjectileLinkManager.requestPathToFile("Select Path to Auto Assign Hardpoint Fire SFX"));
        }
        if (autoTooltip.exists() && autoSound.exists()) {
            tooltipLinks = new ArrayList<>();
            soundLinks = new ArrayList<>();
            tooltipProjectiles = new ArrayList<>();
            soundProjectiles = new ArrayList<>();
            try {
                Scanner scanner = new Scanner(autoTooltip);
                String tagToReplace = "";
                while (scanner.hasNextLine()) {
                    String currentLine = scanner.nextLine();
                    String projectileName = "";
                    String replacement = "";
                    if (!currentLine.isEmpty()) {
                        if (currentLine.startsWith("#") && currentLine.endsWith("#") && tagToReplace.isEmpty()) {
                            tagToReplace = currentLine.substring(1, currentLine.length() - 1);
                        } else {
                            String[] split = currentLine.split("=");
                            if (split.length == 2) {
                                projectileName = split[0];
                                replacement = split[1];
                            }
                        }
                        tooltipLinks.add(new ProjectileLink(tagToReplace, projectileName, replacement));
                        tooltipProjectiles.add(projectileName);
                    }
                }
                scanner.close();
                Scanner scanner2 = new Scanner(autoSound);
                String tagToReplace2 = "";
                while (scanner2.hasNextLine()) {
                    String currentLine = scanner2.nextLine();
                    String projectileName = "";
                    String replacement = "";
                    if (!currentLine.isEmpty()) {
                        if (currentLine.startsWith("#") && currentLine.endsWith("#") && tagToReplace2.isEmpty()) {
                            tagToReplace2 = currentLine.substring(1, currentLine.length() - 1);
                        } else {
                            String[] split = currentLine.split("=");
                            if (split.length == 2) {
                                projectileName = split[0];
                                replacement = split[1];
                            }
                        }
                        soundLinks.add(new ProjectileLink(tagToReplace2, projectileName, replacement));
                        soundProjectiles.add(projectileName);
                    }
                }
                scanner2.close();
            } catch (Exception e) {
                log.error(e);
            }
        }
    }

    public static void readTextLinkFile() {
        links = new ArrayList<>();
        projectiles = new ArrayList<>();
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Normal text file (.txt)", "txt"));
        chooser.setMultiSelectionEnabled(true);
        int result = chooser.showDialog(null, LangClass.getString("openFile"));
        if (result == JFileChooser.APPROVE_OPTION) {
            File[] files = chooser.getSelectedFiles();
            for (File file : files) {
                try {
                    ArrayList<ProjectileLink> linkList = new ArrayList<>();
                    ArrayList<String> projectileList = new ArrayList<>();
                    Scanner scanner = new Scanner(file);
                    String tagToReplace = "";
                    while (scanner.hasNextLine()) {
                        String currentLine = scanner.nextLine();
                        String projectileName = "";
                        String replacement = "";
                        if (!currentLine.isEmpty()) {
                            if (currentLine.startsWith("#") && currentLine.endsWith("#") && tagToReplace.isEmpty()) {
                                tagToReplace = currentLine.substring(1, currentLine.length() - 1);
                            } else {
                                String[] split = currentLine.split("=");
                                if (split.length == 2) {
                                    projectileName = split[0];
                                    replacement = split[1];
                                }
                            }
                            linkList.add(new ProjectileLink(tagToReplace, projectileName, replacement));
                            projectileList.add(projectileName);
                        }
                    }
                    scanner.close();
                    links.add(linkList);
                    projectiles.add(projectileList);
                } catch (Exception e) {
                    log.error(e);
                }
            }
        }
    }

    public static void changeHardpoint(Hardpoint hp) {
        for (int i = 0; i < links.size(); i++) {
            if (!HardpointTypes.isNoWeapon(hp.getType())) {
                int index = projectiles.get(i).indexOf(hp.getProjectile());
                if (index > -1) {
                    ProjectileLink link = links.get(i).get(index);
                    switch (link.tagToReplace.toUpperCase()) {
                        case Tags.TOOLTIP_TEXT:
                            hp.setTooltipText(link.replacementName);
                            break;
                        case Tags.FIRE_SFXEVENT:
                            hp.setFireSound(link.replacementName);
                            break;
                    }
                } else {
                    log.message("Projectile " + hp.getProjectile() + " is not in the Replacement List");
                }
            } else {
                switch (hp.getType().toUpperCase()) {
                    case "HARD_POINT_FIGHTER_BAY":
                        hp.setTooltipText("TEXT_FIGHTER_BAY_HARDPOINT");
                        break;
                    case "HARD_POINT_SHIELD_GENERATOR":
                        hp.setTooltipText("TEXT_SHIELD_GENERATOR_HARDPOINT");
                        break;
                    case "HARD_POINT_ENGINE":
                        hp.setTooltipText("TEXT_ENGINE_HARDPOINT");
                        break;
                    case "HARD_POINT_TRACTOR_BEAM":
                        hp.setTooltipText("TEXT_TRACTOR_BEAM_HARDPOINT");
                        break;
                }
            }
        }
    }

    // @TODO: Create new method with better architecture
	/*public static void processAllHardpoints(UnitsEditor parent) {
		new Thread(new Runnable() {
			@Override
			public void run() {
				ArrayList<Document> docs = UnitsEditor.hardpointData.getHardPointFiles();
				int a = 0;
				for (Document file : docs) {
					ArrayList<Hardpoint> hps = new ArrayList<>();
					Node node = file.getFirstChild();
					NodeList list = node.getChildNodes();
					parent.progressBar.setMaximum(list.getLength());
					for (int i = 0; i < list.getLength(); i++) {
						Hardpoint hp = new Hardpoint();
						Node hardpoint = list.item(i);
						if (hardpoint.getAttributes() != null && hardpoint.getAttributes().getNamedItem("Name") != null) {
							hp.loadHardpintData(hardpoint);
							changeHardpoint(hp);
							hps.add(hp);
							parent.setProgress((int)((((double)i)/((double)list.getLength()))*100d), false);
							final int finalI = i;
							parent.runOnUiThread(new Runnable() {
								@Override
								public void run() {
									parent.progressBar.setValue(finalI);
								}
							});
						}
					}
					writeToFile(hps, new File(Settings.getProperty(Settings.WORKSPACE) + "/XML/"
							+ UnitsEditor.hardpointData.getHardPointFileNames().get(a)));
					a++;
					parent.progressBar.setMaximum(docs.size());
					parent.setProgress((int)((((double)a)/((double)docs.size()))*100d), false);
					final int finalA = a;
					parent.runOnUiThread(new Runnable() {
						@Override
						public void run() {
							parent.progressBar.setValue(finalA);
						}
					});
				}
				parent.setProgress(0, false);
			}
		}).start();
	}*/

    public static void writeToFile(ArrayList<Hardpoint> hps, File file) {
        Document hardpointXML = null;
        DocumentBuilder builder;
        try {
            builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
            hardpointXML = builder.newDocument();
        } catch (ParserConfigurationException e2) {
            log.error(e2);
        }
        // Root
        Element rootElement = hardpointXML.createElement(StringUtil.toTitleCase(Tags.HARDPOINTS, "_"));
        hardpointXML.appendChild(rootElement);
        for (Hardpoint hardpoint : hps) {
            // TODO: Write Hardpoint to XML
			/*Document hardpintDoc = hardpoint.toDocument();
			Node newChild = hardpointXML.importNode(hardpintDoc.getFirstChild(), true);
			rootElement.appendChild(newChild);*/
        }
        hardpointXML.setXmlVersion("1.0");
        hardpointXML.setXmlStandalone(true);
        try {
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            transformer.setOutputProperty(OutputKeys.DOCTYPE_PUBLIC, "");
            DOMSource source = new DOMSource(hardpointXML);
            StreamResult streamResult = new StreamResult(file);
            transformer.transform(source, streamResult);
        } catch (Exception e1) {
            log.error(e1);
        }
    }

    public static String requestPathToFile(String title) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileFilter(new FileNameExtensionFilter("Normal text file (.txt)", "txt"));
        int result = chooser.showDialog(null, LangClass.getString("openFile"));
        if (result == JFileChooser.APPROVE_OPTION) {
            return chooser.getSelectedFile().getAbsolutePath();
        }
        return null;
    }

    public String getPredictedSound(String projName) {
        int index = soundProjectiles.indexOf(projName);
        if (index > -1) {
            ProjectileLink link = soundLinks.get(index);
            return link.replacementName;
        }
        return null;
    }

    public String getPredictedTooltip(String projName) {
        int index = tooltipProjectiles.indexOf(projName);
        if (index > -1) {
            ProjectileLink link = tooltipLinks.get(index);
            return link.replacementName;
        }
        return null;
    }

}
