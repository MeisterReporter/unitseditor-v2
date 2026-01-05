package org.rawedit.unitseditor.petroglyph.files.dat;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.global.OldSettings;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.util.StringUtil;

import java.io.File;
import java.io.FilenameFilter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

public class DATLanguageCollection {

	private static final File TEXT_DIR = new File(OldSettings.getProperty(OldSettings.WORKSPACE) + "\\Text\\");
	private static final File BACKUP = new File(System.getProperty("user.home") +  "\\UnitsEditor\\Backup\\DAT\\");
	private static final Logger log = Logger.getClientInstance();

	private HashMap<String, DATFile> collection;
	private ArrayList<String> languages;

	private boolean debug = Globals.DEBUG;
	
	public DATLanguageCollection() {
		collection = new HashMap<>();
		languages = new ArrayList<>();
		
		// Backup
		File[] textFiles = TEXT_DIR.listFiles(new FilenameFilter() {
			@Override
			public boolean accept(File dir, String name) {
				return name.startsWith("mastertextfile_") && name.endsWith(".dat");
			}
		});
		Backup.backupFiles(BACKUP, Integer.parseInt(OldSettings.getProperty(OldSettings.MAKE_DAT_BACKUPS)), textFiles);
		
		for (File f : TEXT_DIR.listFiles()) {
			String name = f.getName().toLowerCase();
			if (name.endsWith(".dat") && name.startsWith("mastertextfile")) {
				log.message("Parsing file: " + name);
				DATFileParser parser = new DATFileParser();
				DATFile dat = parser.parseFile(f);
				String lang = name.replace("mastertextfile_", "").replace(".dat", "");
				
				this.putDAT(lang.toLowerCase(), dat);
				this.languages.add(lang.toLowerCase());
				log.message("Parsing of file " + name + " successful");
				
				String error = dat.checkIntegrity();
				if(!error.isEmpty()) log.error(error);
			}
		}
	}
	
	public int addEntry(String key, String value, String currentLanguage) {
		for (String s : languages) {
			DATFile file = getDAT(s);
			if (s.equalsIgnoreCase(currentLanguage)) {
				file.addEntry(key, value);
			}else {
				file.addEntry(key, "TODO:");
			}
		}
		
		return Arrays.asList(getKeyStrings(currentLanguage)).indexOf(key);
	}
	
	public void putDAT(String language, DATFile dat) {
		collection.put(language, dat);
	}
	
	public DATFile getDAT(String language) {
		return collection.get(language.toLowerCase());
	}
	
	public String getValue(String language, String key) {
		return collection.get(language.toLowerCase()).getValue(key);
	}
	
	public DATKeyRecord[] getKeys(String language) {
		return collection.get(language.toLowerCase()).getKeyTable().toArray(new DATKeyRecord[collection.get(language.toLowerCase()).getKeyTable().size()]);
	}
	
	public String[] getKeyStrings(String language) {
		DATKeyRecord[] keys = getKeys(language.toLowerCase());
		String[] result = new String[keys.length];
		
		for (int i = 0; i < keys.length; i++) {
			DATKeyRecord key = keys[i];
			result[i] = key.key;
		}
		
		return result;
	}

	public String[] getLanguages() {
		return languages.toArray(new String[languages.size()]);
	}
	
	public String[] getLanguagesUppercase() {
		String[] result = new String[languages.size()];
		
		for (int i = 0; i < result.length; i++) {
			result[i] = StringUtil.toTitleCase(languages.get(i), " ");
		}
		
		return result;
	}
	
	public void saveToFile() {
		for (String lang : languages) {
			try {
				DATFile dat = getDAT(lang);
				if (dat.isChanged()) {
					String error = dat.checkIntegrity();
					if (error.isEmpty()) {
						long getByteTimeBefore = System.currentTimeMillis();
						byte[] bytes = dat.getBytes();
						log.message("Getting bytes from DATFile " + lang + " took " + (System.currentTimeMillis() - getByteTimeBefore) + "ms");
						
						long saveTimeBefore = System.currentTimeMillis();
						String workspace = OldSettings.getProperty(OldSettings.WORKSPACE);
						File output = new File(workspace + "\\Text\\mastertextfile_" + lang + ".dat");
						
						Files.write(output.toPath(), bytes);
						log.message("Writing bytes to file " + output.getName() + " took " + (System.currentTimeMillis() - saveTimeBefore) + "ms");
						
						dat.setChanged(false);
					}else {
						log.error(error);
					}
				}else {
					log.warning("File " + lang + " was not changed");
				}
			} catch (Exception e) {
				log.error(e);
			}
		}
	}
}
