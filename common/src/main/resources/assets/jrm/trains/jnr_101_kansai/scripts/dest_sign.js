function drawSign(graphics, text, x, y, width, fontSize, scale) {
    let font = readFont("jrm:fonts/jnrfont_n.ttf").deriveFont(AffineTransform.getScaleInstance(scale, 1)).deriveFont(Font.PLAIN, fontSize);
    let metrics = graphics.getFontMetrics(font);
    while (metrics.stringWidth(text) > width && fontSize > 18) {
        fontSize -= 1;
        font = font.deriveFont(Font.PLAIN, fontSize);
        metrics = graphics.getFontMetrics(font);
    }

    graphics.setFont(font);
    graphics.drawString(text, x - metrics.stringWidth(text) / 2, y - metrics.getHeight() / 2 + metrics.getAscent());
}

const destination = String(train.destination_station_name);
const operationNumber = String(train.operation_number);
if (destination || operationNumber) {
    const surface = drawMat("mat_tex_004.001", 600, 600, 0);
    if (state.destination !== destination || state.operationNumber !== operationNumber) {
        const graphics = surface.graphics();
        surface.clear();
        graphics.drawImage(readImg("jrm:trains/jnr_101_kansai/textures/dpn_paint.png"), 0, 0);
        graphics.setColor(new Color(20 / 255.0, 20 / 255.0, 16 / 255.0, 1.0));
        for (let i = 0; i < 3; i++) {
            drawSign(graphics, operationNumber.charAt(i), 84 + i * 36, 138, 34, 42, 0.85);
        }

        drawSign(graphics, destination, 475, 126, 108, 46, 0.55);
        state.destination = destination;
        state.operationNumber = operationNumber;
    }
}
