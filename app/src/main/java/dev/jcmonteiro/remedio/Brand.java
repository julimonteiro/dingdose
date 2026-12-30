package dev.jcmonteiro.remedio;

import android.graphics.LinearGradient;
import android.graphics.Shader;

/** The icon's gradient: blue, pink, coral, orange. */
final class Brand {
    static final int BLUE = 0xFF6DB3F8, PINK = 0xFFC679C4, CORAL = 0xFFF26D6D, ORANGE = 0xFFFFA85C;

    static Shader across(float x0, float y0, float x1, float y1) {
        return new LinearGradient(x0, y0, x1, y1, new int[]{BLUE, PINK, CORAL, ORANGE},
                new float[]{0, 0.4f, 0.7f, 1}, Shader.TileMode.CLAMP);
    }
}
