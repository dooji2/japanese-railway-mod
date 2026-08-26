const surface = drawMat("mat_tex_004.001", 600, 600, 0);
const destination = String(train.destination_station_name);
if (state.destination !== destination) {
    const graphics = surface.graphics();
    surface.clear();
    graphics.drawImage(readImg("jrm:trains/jnr_101/textures/dpn.bmp"), 0, 0);
    graphics.drawImage(readImg("jrm:trains/jnr_101/textures/dpn_1.png"), 0, 0);

    let fontSize = 32;
    let font = readFont("jrm:fonts/mplusrounded1c_regular.ttf").deriveFont(Font.PLAIN, fontSize);
    let metrics = graphics.getFontMetrics(font);
    while (metrics.stringWidth(destination) > 112 && fontSize > 18) {
        font = font.deriveFont(Font.PLAIN, --fontSize);
        metrics = graphics.getFontMetrics(font);
    }

    graphics.setFont(font);
    graphics.setColor(new Color(20 / 255.0, 20 / 255.0, 16 / 255.0, 1.0));
    graphics.drawString(destination, 475 - metrics.stringWidth(destination) / 2, 96 + (44 - metrics.getHeight()) / 2 + metrics.getAscent());
    state.destination = destination;
}
