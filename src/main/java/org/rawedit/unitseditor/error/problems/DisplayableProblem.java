package org.rawedit.unitseditor.error.problems;

import javax.swing.UIManager;
import java.awt.Color;

public class DisplayableProblem {

	public enum Type {
		INFO,
		WARNING,
		PROBLEM,
		CRITICAL
	}

	private String type = "";
	private String message = "";
	private String tag = "$none$";
	private Color fontColor = UIManager.getColor("Panel.foreground");

	public DisplayableProblem() {}

	public DisplayableProblem(String type, String message) {
		this.setType(type);
		this.setMessage(message);
	}

	public DisplayableProblem(Type type, String message) {
		this.setType(type);
		this.setMessage(message);
	}
	
	public DisplayableProblem(String type, String message, String tag) {
		this.setType(type);
		this.setMessage(message);
		this.setTag(tag);
	}

	public DisplayableProblem(Type type, String message, String tag) {
		this.setType(type);
		this.setMessage(message);
		this.setTag(tag);
	}

	public void setMessage(String message) {
		this.message = message;
	}

	public void setType(String type) {
		this.type = type.toUpperCase();
		if(type.equalsIgnoreCase("info")) {
			this.fontColor = UIManager.getColor("Panel.foreground");
		}else if (type.equalsIgnoreCase("warning")) {
			this.fontColor = Color.yellow;
		}else if (type.equalsIgnoreCase("problem")) {
			this.fontColor = Color.orange;
		}else if (type.equalsIgnoreCase("critical")) {
			this.fontColor = Color.red;
		}
	}

	public void setType(Type type) {
		switch(type) {
			case INFO:
				this.type = "INFO";
				this.fontColor = UIManager.getColor("Panel.foreground");
				break;
			case WARNING:
				this.type = "WARNING";
				this.fontColor = Color.yellow;
				break;
			case PROBLEM:
				this.type = "PROBLEM";
				this.fontColor = Color.orange;
				break;
			case CRITICAL:
				this.type = "CRITICAL";
				this.fontColor = Color.red;
				break;
		}
	}

	public void setFontColor(Color color) {
		this.fontColor = color;
	}

	public Color getFontColor() {
		return this.fontColor;
	}

	public String getText() {
		return this.type + ": " + this.message;
	}

	public String getTag() {
		return tag;
	}

	public void setTag(String tag) {
		this.tag = tag;
	}

	public String getType() {
		return type;
	}

	/**
	 * Equals compares the tag of the DisplayableProblem
	 */
	@Override
	public boolean equals(Object obj) {
		if (obj instanceof DisplayableProblem pb) {
            return this.tag.equals(pb.getTag());
		}else {
			return false;
		}
	}
	
}
