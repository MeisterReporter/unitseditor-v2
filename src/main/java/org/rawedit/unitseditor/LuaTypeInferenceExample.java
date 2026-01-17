package org.rawedit.unitseditor;

import org.rawedit.unitseditor.parser.EaWLuaParser;

/**
 * Empire at War LUA Type Inference System
 * <p>
 * Uses ANTLR4 to parse LUA code and infer types for variables,
 * enabling accurate documentation lookup for method calls.
 * <p>
 * Example:
 * obj = Find_First_Object("Archammer")
 * obj.Get_Bone_Position(bone)
 * <p>
 * Inference:
 * Find_First_Object returns GameObject
 * → obj is GameObject
 * → obj.Get_Bone_Position is GameObject.Get_Bone_Position
 * → lookup documentation for "GameObject.Get_Bone_Position"
 */
public class LuaTypeInferenceExample {

    /**
     * Example usage
     */
    public static void main(String[] args) throws Exception {
        EaWLuaParser parser = new EaWLuaParser();

        // Example LUA code
        String luaCode =
                "obj = Find_First_Object(\"Archammer\")\n" +
                        "obj.Get_Bone_Position(bone)\n" +
                        "Find_First_Object(\"Archammer\").Get_Bone_Position(bone)\n" +
                        "\n" +
                        "player = Find_Player(\"EMPIRE\")\n" +
                        "credits = player.Get_Credits()\n" +
                        "\n" +
                        "units = Find_All_Objects_Of_Type(\"X-Wing_Squadron\")\n" +
                        "for _, unit in pairs(units) do\n" +
                        "    pos = unit.Get_Position()\n" +
                        "end\n";

        System.out.println("Analyzing LUA code:\n" + luaCode);
        System.out.println("\nType Inference Results:");
        System.out.println("=".repeat(60));

        parser.parse(luaCode);

        System.out.println(parser.generalizeExpression("unit.Get_Position()"));
    }
}