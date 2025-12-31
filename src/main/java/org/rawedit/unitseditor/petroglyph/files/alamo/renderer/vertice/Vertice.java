package org.rawedit.unitseditor.petroglyph.files.alamo.renderer.vertice;

public class Vertice {

	private double x = 0;
	private double y = 0;
	private double z = 0;

	public Vertice(double x, double y, double z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public Vertice() {

	}

	public double getX() {
		return x;
	}

	public void setX(double x) {
		this.x = x;
	}

	public double getY() {
		return y;
	}

	public void setY(double y) {
		this.y = y;
	}

	public double getZ() {
		return z;
	}

	public void setZ(double z) {
		this.z = z;
	}

	public double get(int i) {
		switch (i) {
			case 0:
				return this.x;
			case 1:
				return this.y;
			case 2:
				return this.z;
		
			default:
				return 0;
		}
	}
	
	public void set(int i, double val) {
		switch (i) {
			case 0:
				this.x = val;
				break;
			case 1:
				this.y = val;
				break;
			case 2:
				this.z = val;
				break;
		
			default:
				break;
		}
	}
	
	@Override
	public String toString() {
		return "Vertice [x=" + x + ", y=" + y + ", z=" + z + "]";
	}

}
