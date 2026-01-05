package org.rawedit.unitseditor.hardpoints.projectiles;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.global.OldSettings;
import org.rawedit.unitseditor.global.Tags;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;

@SuppressWarnings({"unused"})
public class ProjectileData {

	public static final Logger log = Logger.getClientInstance();

	private ArrayList<Document> projectiles = new ArrayList<>();
	private ArrayList<String> allProjectileNames = new ArrayList<>();
	private String WORKSPACE;
	private OldSettings settings;
	private File xmlDir;
	private boolean init = true;

	public ProjectileData(OldSettings settings) {
		if (settings != null) {
			this.settings = settings;
			WORKSPACE = settings.getWorkspacePath();
			File workspaceDir = new File(WORKSPACE);
			xmlDir = new File(workspaceDir.getAbsolutePath() + "/xml/");
			if (!xmlDir.exists()) {
				log.warning(xmlDir.getAbsolutePath() + " does not exist");
				return;
			}
			if (settings.getProps().getProperty(OldSettings.PROJECTILE_FILE) != null
					&& !settings.getProps().getProperty(OldSettings.PROJECTILE_FILE).isEmpty()) {
				setFile(settings.getProps().getProperty(OldSettings.PROJECTILE_FILE));
			} else {
				changeFile();
			}
			init = false;
		} else {
			log.info("Settings are null");
		}
	}

	public void changeFile() {
		// @TODO: Implement better method
		/*JFileChooser chooser = new JFileChooser(new File(WORKSPACE));
		chooser.setMultiSelectionEnabled(true);
		FileFilter filter = new FileNameExtensionFilter("Empire at War XMLs (.xml)", "xml");
		chooser.setFileFilter(filter);
		int ergebnis = chooser.showDialog(parent.getContentPane(), LangClass.getString("selectProjectileFile"));
		if (ergebnis == JFileChooser.APPROVE_OPTION) {
			File[] files = chooser.getSelectedFiles();
			StringBuilder pFiles = new StringBuilder();
			for(File pFile : files) {
				if (pFile.exists()) {
					log.message("Projectiles: " + pFile.getName());
					if(pFiles.isEmpty()) {
						pFiles = new StringBuilder(pFile.getName());
					}else {
						pFiles.append(",").append(pFile.getName());
					}
				} else {
					int result = JOptionPane.showConfirmDialog(
						    parent.getContentPane(),
						    "The selected Projectilefile does not exist.",
						    "Critical Error",
						    JOptionPane.DEFAULT_OPTION,
						    JOptionPane.ERROR_MESSAGE);
					if(result == JOptionPane.OK_OPTION) {
						if(init) {
							System.exit(0);
						}else {
							changeFile();
							return;
						}
					}
				}
			}
			setFile(pFiles.toString());
		} else {
			int result = JOptionPane.showConfirmDialog(
				    parent.getContentPane(),
				    "No Projectile file selected.",
				    "Critical Error",
				    JOptionPane.DEFAULT_OPTION,
				    JOptionPane.ERROR_MESSAGE);
			if(result == JOptionPane.OK_OPTION) {
				if(init) {
					System.exit(0);
				}
			}
		}*/
	}

	private void setFile(String files) {
		log.message("Projectile Files to Set " + files);
		String[] fileNames = files.split(",");
		for(String fileName : fileNames) {
			File projectileFile = new File(xmlDir.getAbsolutePath() + "/" + fileName);
			try {
				if (projectileFile.exists()) {
					DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
					Document parsedFile = documentBuilder.parse(projectileFile);
					projectiles.add(parsedFile);
					if (validateFile(parsedFile)) {
						if (settings.getProps().getProperty(OldSettings.PROJECTILE_FILE) == null
								|| settings.getProps().getProperty(OldSettings.PROJECTILE_FILE).isEmpty()
								|| !settings.getProps().getProperty(OldSettings.PROJECTILE_FILE).equalsIgnoreCase(files)) {
							OldSettings.writeSettings(OldSettings.PROJECTILE_FILE, files);
							log.message("Refreshed Settings");
							log.message("Projectile Files: " + settings.getProps().getProperty(OldSettings.PROJECTILE_FILE));
						}else {
							log.message("No Update for the Projectile file needed");
							log.message("Projectile Files: " + settings.getProps().getProperty(OldSettings.PROJECTILE_FILE));
						}
					} else {
						log.error("Projectile file is not valid!");
						// @TODO: Spawn dialog without parent
						/*int result = JOptionPane.showConfirmDialog(
							    parent.getContentPane(),
							    "Projectile file is not valid.",
							    "File not valid",
							    JOptionPane.DEFAULT_OPTION,
							    JOptionPane.ERROR_MESSAGE);
						if(result == JOptionPane.OK_OPTION) {
							changeFile();
							return;
						}*/
					}
				} else {
					log.error("Projectile file could not be found!");
					String[] options = {"Ok"};
					// @TODO: Spawn dialog without parent
					/*int result = JOptionPane.showConfirmDialog(
						    parent.getContentPane(),
						    "Projectile file could not be found.",
						    "File not found",
						    JOptionPane.DEFAULT_OPTION,
						    JOptionPane.ERROR_MESSAGE);
					if(result == JOptionPane.OK_OPTION) {
						changeFile();
						return;
					}*/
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
			}else if(childs.item(i).getNodeType() != Node.COMMENT_NODE && childs.item(i).getNodeType() != Node.TEXT_NODE) {
				error = true;
			}
		}
		return !error;
	}

	public Node loadProjectileNodeByName(String name) {
		log.message("Searching projectile node " + name);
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
		log.message("No Projectile Node Found with name " + name);
		return null;
	}

	public Projectile loadProjectileByName(String name, ArrayList<DisplayableProblem> problems) {
		log.message("Searching projectile " + name);
		if (loadProjectileNodeByName(name) == null) {
			log.message("No Projectile Found with name " + name);
			if(problems != null) {
				problems.add(new DisplayableProblem("problem", "No Projectile Found with name " + name));
			}
			return null;
		}
		return new Projectile(loadProjectileNodeByName(name));
	}

	public ArrayList<String> getAllProjectileNames() {
		allProjectileNames.clear();
		for(Document doc : projectiles) {
			validateFile(doc);
		}
		return allProjectileNames;
	}
}
