const surface = drawMat("screen", 928, 196, 100, true);
const graphics = surface.graphics();
const face = readFont("jrm:fonts/mplusrounded1c_regular.ttf");
const yellow = new Color(0xd9e39a);
const white = new Color(0xe4f9fc);
const dark = new Color(0x171c25);

function text(value, x, baseline, size, width, center, color, style = Font.BOLD) {
    let font = face.deriveFont(style, size);
    let length = graphics.getFontMetrics(font).stringWidth(value);
    if (length > width) {
        font = face.deriveFont(style, size * width / length);
        if (center) {
            length = graphics.getFontMetrics(font).stringWidth(value);
        }
    }

    graphics.setFont(font);
    graphics.setColor(color);
    const offset = center ? (width - length) / 2 : 0;
    graphics.drawString(value, x + offset, baseline);
}

function badge(x, y, width, height) {
    graphics.setColor(yellow);
    graphics.fillRoundRect(x, y, width, height, 13, 13);
    graphics.setColor(white);
    graphics.fillRoundRect(x + 5, y + 5, width - 10, height - 10, 8, 8);
}

graphics.setColor(dark);
graphics.fillRect(0, 0, 832, 196);
graphics.setPaint(new GradientPaint(0, 0, new Color(0x253141), 832, 88, dark));
graphics.fillRect(0, 0, 832, 64);
badge(23, 8, 55, 51);
text("JB", 28, 45, 32, 45, true, dark);

const first = arrivals[0];
const second = arrivals[1];
const routeName = !second.destination || first.route_name === second.route_name ? first.route_name : "";
const serviceType = routeName && (!second.destination || first.service_type === second.service_type) ? first.service_type : "";
text(routeName || "発車案内", 89, serviceType ? 29 : 42, 23, 170, false, white);
if (serviceType) {
    text("（" + serviceType + "）", 88, 52, 22, 170, false, white);
}

const destinations = second.destination && second.destination !== first.destination ? first.destination + " / " + second.destination : first.destination;
text(direction_heading || destinations, 274, 47, 37, 534, false, white);

for (let rowIndex = 0; rowIndex < 2; rowIndex++) {
    const arrival = arrivals[rowIndex];
    const destination = arrival.destination;
    const rowY = 66 + rowIndex * 65;
    if (rowIndex === 0 || destination) {
        const separatorY = rowY - 3;
        graphics.setPaint(new GradientPaint(0, separatorY, new Color(0x49616c), 416, separatorY, new Color(0xe5f2f5), true));
        graphics.fillRect(0, separatorY, 832, 3);
    }

    if (!destination) {
        continue;
    }

    const service = arrival.service_name || arrival.service_type;
    if (service) {
        graphics.setColor(new Color(0x263542));
        graphics.fillRect(24, rowY + 9, 222, 47);
        text(service, 29, rowY + 47, 42, 212, true, white);
    }

    if (arrival.scheduled_arrival_time_ms >= 0) {
        const date = new Date(arrival.scheduled_arrival_time_ms);
        const time = ("0" + date.getHours()).slice(-2) + ":" + ("0" + date.getMinutes()).slice(-2);
        text(time, 293, rowY + 55, 69, 193, false, white);
    }

    if (arrival.platform) {
        const platform = arrival.platform.replace(/^(?:platform\s+|p\s*)(?=\d)/i, "");
        badge(493, rowY + 8, 46, 47);
        text("P", 498, rowY + 29, 19, 36, true, dark);
        text(platform, 498, rowY + 47, 20, 36, true, dark);
    }

    text(destination, 550, rowY + 54, 53, 258, false, white, Font.PLAIN);
}

graphics.setColor(new Color(0x151515));
graphics.fillRect(832, 0, 96, 196);
if (platform_number) {
    const font = face.deriveFont(Font.BOLD, 192);
    const outline = font.createGlyphVector(graphics.getFontMetrics(font).getFontRenderContext(), platform_number).getOutline();
    const bounds = outline.getBounds2D();
    if (!bounds.isEmpty()) {
        const scale = Math.min(90 / bounds.getWidth(), 182 / bounds.getHeight());
        graphics.translate(880, 98);
        graphics.scale(scale, scale);
        graphics.translate(-bounds.getCenterX(), -bounds.getCenterY());
        graphics.setColor(new Color(0xe9f3f5));
        graphics.fill(outline);
    }
}
