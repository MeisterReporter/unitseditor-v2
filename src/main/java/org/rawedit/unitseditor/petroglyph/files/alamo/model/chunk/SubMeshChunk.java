package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import javafx.geometry.Point2D;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.point.MyPoint;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.shapes.MyPolygon;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.vertice.Vertice;

import java.util.ArrayList;

public class SubMeshChunk {

    private ArrayList<Vertice> vertices = new ArrayList<>();
    private ArrayList<MyPolygon> faces = new ArrayList<>();
    private ArrayList<Integer> verticesIndex = new ArrayList<>();
    private ArrayList<Point2D> uvMap = new ArrayList<>();

    private MaterialInfo materialInfo;

    private int expectedVerticesCount = 0;
    private int expectedFacesCount = 0;
    private int boneIndex = 0;
    private int faceOffset = 0;
    private int vertexType = 1;

    private boolean visible;

    private String name = "";

    public SubMeshChunk() {
        this.visible = true;
    }

    public ArrayList<Vertice> getVertices() {
        return vertices;
    }

    public void setVertices(ArrayList<Vertice> vertices) {
        this.vertices = vertices;
    }

    public void createFaces() {
        int offset = 0;
        for (int i = 0; i < expectedFacesCount; i++) {
            int vi1 = verticesIndex.get(i + offset + 0);
            int vi2 = verticesIndex.get(i + offset + 1);
            int vi3 = verticesIndex.get(i + offset + 2);
            offset += 2;
            MyPoint[] points = new MyPoint[3];
            Vertice v1 = vertices.get(vi1);
            points[0] = new MyPoint(v1.getX(), v1.getY(), v1.getZ());
            Vertice v2 = vertices.get(vi2);
            points[1] = new MyPoint(v2.getX(), v2.getY(), v2.getZ());
            Vertice v3 = vertices.get(vi3);
            points[2] = new MyPoint(v3.getX(), v3.getY(), v3.getZ());

            MyPolygon poly = new MyPolygon(points);
            faces.add(poly);
        }
    }

    public ArrayList<MyPolygon> getFaces() {
        return faces;
    }

    public void setFaces(ArrayList<MyPolygon> faces) {
        this.faces = faces;
    }

    public int getBoneIndex() {
        return boneIndex;
    }

    public void setBoneIndex(int boneIndex) {
        this.boneIndex = boneIndex;
    }

    public int getFaceOffset() {
        return faceOffset;
    }

    public void setFaceOffset(int faceOffset) {
        this.faceOffset = faceOffset;
    }

    public int getExpectedVerticesCount() {
        return expectedVerticesCount;
    }

    public void setExpectedVerticesCount(int expectedVerticesCount) {
        this.expectedVerticesCount = expectedVerticesCount;
    }

    public int getExpectedFacesCount() {
        return expectedFacesCount;
    }

    public void setExpectedFacesCount(int expectedFacesCount) {
        this.expectedFacesCount = expectedFacesCount;
    }

    public ArrayList<Integer> getVerticesIndex() {
        return verticesIndex;
    }

    public void setVerticesIndex(ArrayList<Integer> verticesIndex) {
        this.verticesIndex = verticesIndex;
    }

    public void appendVertice(Vertice vertice) {
        this.vertices.add(vertice);
    }

    public long getNumberVertices() {
        return vertices.size();
    }

    public long getNumberFaces() {
        return faces.size();
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getVertexType() {
        return vertexType;
    }

    public void setVertexType(int vertexType) {
        this.vertexType = vertexType;
    }

    public ArrayList<Point2D> getUVMap() {
        return uvMap;
    }

    public float[] getUVMapArray() {
        float[] array = new float[uvMap.size() * 2];
        for (int i = 0; i < uvMap.size(); i += 2) {
            array[i] = (float) uvMap.get(i).getX();
            array[i + 1] = (float) uvMap.get(i).getY();
        }

        return array;
    }

    public int indexOfUV(Point2D uv) {
        float[] arr = getUVMapArray();
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == ((float) uv.getX()) && arr[i + 1] == ((float) uv.getY())) {
                return i;
            }
        }

        return -1;
    }

    public void setUVMap(ArrayList<Point2D> uvMap) {
        this.uvMap = uvMap;
    }

    public void addToUVMap(float[] uvs) {
        this.uvMap.add(new Point2D(uvs[0], uvs[1]));
    }

    public MaterialInfo getMaterialInfo() {
        return materialInfo;
    }

    public void setMaterialInfo(MaterialInfo materialInfo) {
        this.materialInfo = materialInfo;
    }

}
