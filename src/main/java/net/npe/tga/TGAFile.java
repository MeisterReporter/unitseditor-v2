package net.npe.tga;

import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDTableRecord;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

public class TGAFile {

	public static final String RESIZE = "$Resize$";
	
	private static final int BORDER_STRENGTH = 1;
	private static final int CHECKING_ADDITIONAL_WIDTH_HEIGHT = (BORDER_STRENGTH * 2) * 2;
	
	private BufferedImage data;
	private int width = 0;
	private int height = 0;
	
	private boolean debug = Globals.DEBUG;
	
	public TGAFile(File f) {
		try {
			// Create byte buffer
			FileInputStream in = new FileInputStream(f);
			byte[] buffer = new byte[in.available()];
			in.read(buffer);
			in.close();
			
			// Read Data
			int[] pixels = TGAReader.read(buffer, TGAReader.ARGB);
			width = TGAReader.getWidth(buffer);
			height = TGAReader.getHeight(buffer);
			
			// Bring the bytes into correct format
			data = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
			data.setRGB(0, 0, width, height, pixels, 0, width);
		} catch (Exception e) {
			System.out.println("Creating TGAFile failed: " + f != null ? f.getName() : "File is empty");
			e.printStackTrace();
		}
	}

	public BufferedImage getImage(int pX, int pY, int width, int height) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		int[][] data = getSectionData(pX, pY, width, height);
		
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				image.setRGB(x, y, data[y][x]);
			}
		}
		return image;
	}
	
	public void writeImage(int pX, int pY, int width, int height, int[] pixels) {
		data.setRGB(pX, pY, width, height, pixels, 0, width);
	}
	
	public int[][] getSectionData(int pX, int pY, int width, int height) {
		int[][] data = new int[height][width];
		
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				data[y][x] = this.data.getRGB(x + pX, y + pY);
			}
		}
		
		return data;
	}
	
	public MTDTableRecord findFreeArea(String key, int width, int height) {
		MTDTableRecord record = new MTDTableRecord(key, 0, 0, width, height, true);
		
		for (int y = 0; y < this.height; y++) {
			for (int x = 0; x < this.width; x++) {
				// Check Area
				Color c = new Color(data.getRGB(x, y), true);
				if (c.getAlpha() == 0) {
					boolean validArea = true;
					int cHeight = CHECKING_ADDITIONAL_WIDTH_HEIGHT;
					int cWidth = CHECKING_ADDITIONAL_WIDTH_HEIGHT;
					
					// Check out of Bounds
					if (y + height + cHeight > this.height || x + width + cWidth > this.width) {
						if (debug) System.out.println("Out of Bounds, must be rezised");
						
						return new MTDTableRecord(RESIZE, 0, 0, width + cWidth, height + cHeight, false);
					}
					
					for (int kY = y; kY < y + height + cHeight; kY++) {
						for (int kX = x; kX < x + width + cWidth; kX++) {
							Color c2 = new Color(data.getRGB(kX, kY), true);
							// @TODO: Fix statement
							// if (c2.getAlpha() != 0 || UnitsEditor.megaTextureDirectory.getTextureDirectory().isInsideRecords(x, y, width + cWidth, height + cHeight)) {
							if (c2.getAlpha() != 0) {
								validArea = false;
								
								if (debug) System.out.println("Area X: " + x + " Y: " + y +" Width: " + width + " Height: " + height + " is invalid");
								
								Color right = new Color(data.getRGB(kY, kX + 1));
								Color down = new Color(data.getRGB(kY + 1, kX));
								Color diagonal = new Color(data.getRGB(kY + 1, kX + 1));
								
								if (right.getAlpha() == 0) {
									x = kX + 1;
									y = kY;
								}else if(diagonal.getAlpha() == 0) {
									x = kX + 1;
									y = kY + 1;
								}else if(down.getAlpha() == 0) {
									x = kX;
									y = kY + 1;
								}
								
								kY = y + height + CHECKING_ADDITIONAL_WIDTH_HEIGHT;
								
								break;
							}
						}
					}
					
					if (validArea) {
						if (debug) System.out.println("Found Valid Area");
						record.setXPosition(x + (x == 0 ? BORDER_STRENGTH : (BORDER_STRENGTH * 2)));
						record.setYPosition(y + (y == 0 ? BORDER_STRENGTH : (BORDER_STRENGTH * 2)));
						if (debug) System.out.println(record);
						
						y = this.height;
						break;
					}
				}
			}
		}
		
		return record;
	}
	
	public void resize(int newWidth, int newHeight) {
		// Feed previous data into new Image
		BufferedImage img = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_ARGB);
		int[] rgb = data.getRGB(0, 0, width, height, null, 0, width);
		img.setRGB(0, 0, width, height, rgb, 0, width);
		// Set new Data
		data = img;
		// Init new Area to transparent
		for (int y = height + 1; y < newHeight; y++) {
			for (int x = width + 1; x < newWidth; x++) {
				data.setRGB(x, y, new Color(0, 0, 0, 0).getRGB());
			}
		}
		
		// Update Size
		width = newWidth;
		height = newHeight;
	}
	
	public void saveToFile(File f) {
		try {
			if (f != null) {
				long bufferTime = System.currentTimeMillis();
				int[] pixels = getImage(0, 0, width, height).getRGB(0, 0, width, height, null, 0, width);
				byte[] buffer = TGAWriter.write(pixels, width, height, TGAReader.ARGB);
				if (debug) System.out.println("Creating byte buffer for TGA took " + (System.currentTimeMillis() - bufferTime) + "ms");
				
				long writeTime = System.currentTimeMillis();
				FileOutputStream out = new FileOutputStream(f);
				out.write(buffer);
				out.close();
				if (debug) System.out.println("Writing to File " + f.getName() + " took " + (System.currentTimeMillis() - writeTime) + "ms");
			}
		}catch (Exception e) {
			e.printStackTrace();
		}
	}
	
	// Getter

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	@Override
	public String toString() {
		String s = "TGAFile [";
		
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				Color c = new Color(data.getRGB(x, y));
				s += "X: " + x + " Y:" + y + " Color: " + c.toString() + ", ";
			}
		}
		
		s += "]";
		
		return s;
	}
	
}
