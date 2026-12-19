package fr.arnisgps.pad;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;

/**
 * Entrées de la manette, nommées par leur POSITION (disposition GLFW/SDL) : "bas", "droite", "gauche", "haut".
 * Sur une manette Switch : bas = B, droite = A, gauche = Y, haut = X.
 * Les directions des sticks sont des entrées "numériques" (utiles pour piloter des touches).
 */
public enum PadInput {
    BTN_BOTTOM("btn_bottom", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_A),
    BTN_RIGHT("btn_right", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_B),
    BTN_LEFT("btn_left", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_X),
    BTN_TOP("btn_top", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_Y),
    L("l", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER),
    R("r", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER),
    ZL("zl", Type.TRIGGER, GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER),
    ZR("zr", Type.TRIGGER, GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER),
    L3("l3", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_LEFT_THUMB),
    R3("r3", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_THUMB),
    MINUS("minus", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_BACK),
    PLUS("plus", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_START),
    HOME("home", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_GUIDE),
    DPAD_UP("dpad_up", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP),
    DPAD_DOWN("dpad_down", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_DPAD_DOWN),
    DPAD_LEFT("dpad_left", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_DPAD_LEFT),
    DPAD_RIGHT("dpad_right", Type.BUTTON, GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT),
    LS_UP("ls_up", Type.AXIS_NEG, GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y),
    LS_DOWN("ls_down", Type.AXIS_POS, GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y),
    LS_LEFT("ls_left", Type.AXIS_NEG, GLFW.GLFW_GAMEPAD_AXIS_LEFT_X),
    LS_RIGHT("ls_right", Type.AXIS_POS, GLFW.GLFW_GAMEPAD_AXIS_LEFT_X),
    RS_UP("rs_up", Type.AXIS_NEG, GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y),
    RS_DOWN("rs_down", Type.AXIS_POS, GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y),
    RS_LEFT("rs_left", Type.AXIS_NEG, GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X),
    RS_RIGHT("rs_right", Type.AXIS_POS, GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X);

    enum Type { BUTTON, TRIGGER, AXIS_NEG, AXIS_POS }

    private final String id;
    private final Type type;
    private final int index;

    PadInput(String id, Type type, int index) {
        this.id = id;
        this.type = type;
        this.index = index;
    }

    /** Identifiant utilisé dans le fichier de config et dans les textes de langue. */
    public String id() { return id; }

    public String langKey() { return "pad.arnisgps.input." + id; }

    boolean read(GLFWGamepadState st, double stickThreshold) {
        return switch (type) {
            case BUTTON -> st.buttons(index) != 0;
            case TRIGGER -> st.axes(index) > 0.0f;          // au repos : -1, appuyé à fond : +1
            case AXIS_NEG -> st.axes(index) < -stickThreshold;
            case AXIS_POS -> st.axes(index) > stickThreshold;
        };
    }
}
