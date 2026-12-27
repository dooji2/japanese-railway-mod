const surface = drawMat("screen", 2240, 320, 100, true);
const graphics = surface.graphics();
const face = readFont("jrm:fonts/mplus1p_bold.ttf");
const white = new Color(0xffffff);
const green = new Color(0x6cfeb5);
const blue = new Color(0x18367f);
const dots = new BufferedImage(224, 32, BufferedImage.TYPE_INT_RGB);
const display = dots.createGraphics();

function text(graphics, value, x, baseline, size, width, center, color, style = Font.BOLD, scale = true) {
    let font = face.deriveFont(style, size);
    let length = graphics.getFontMetrics(font).stringWidth(value);
    if (length > width) {
        font = scale ? font.deriveFont(AffineTransform.getScaleInstance(width / length, 1)) : face.deriveFont(style, size * width / length);
        if (center) {
            length = graphics.getFontMetrics(font).stringWidth(value);
        }
    }

    graphics.setFont(font);
    graphics.setColor(color);
    const offset = center ? (width - length) / 2 : 0;
    graphics.drawString(value, x + offset, baseline);
}

display.scale(0.1, 0.1);
display.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
display.setColor(new Color(0x1e2024));
display.fillRect(0, 0, 2240, 320);
for (let rowIndex = 0; rowIndex < 2; rowIndex++) {
    let arrival = arrivals[rowIndex];
    let destination = arrival.destination.replace(/^([一-龯])([一-龯])$/, "$1\u3000$2");
    let rowY = rowIndex * 160;
    if (!destination) {
        continue;
    }

    let serviceType = arrival.service_type;
    let serviceName = arrival.service_name;
    if (serviceType || serviceName) {
        let color = new Color(arrival.service_text_color);
        display.setColor(new Color(arrival.service_background_color));
        display.fillRect(0, rowY, 780, 160);
        text(display, serviceType, 0, rowY + 141, 170, serviceName ? 500 : 780, false, color);
        if (serviceName) {
            text(display, serviceName, 510, rowY + 146, 176, 260, true, color, Font.BOLD, false);
        }
    }

    if (arrival.scheduled_departure_time_ms >= 0) {
        let date = new Date(arrival.scheduled_departure_time_ms);
        let time = date.getHours() + ":" + ("0" + date.getMinutes()).slice(-2);
        text(display, time, 880, rowY + 146, 190, 390, true, white);
    }

    text(display, destination, 1280, rowY + 139, 160, 480, true, white, Font.PLAIN);
    text(display, "指定席", 1880, rowY + 141, 150, 350, true, green);
}

display.dispose();

graphics.setColor(new Color(0x080b0f));
graphics.fillRect(0, 0, 2240, 320);
for (let y = 0; y < 32; y++) {
    for (let x = 0; x < 224; x++) {
        graphics.setColor(new Color(dots.getRGB(x, y)));
        graphics.fillRoundRect(x * 10 + 1, y * 10 + 1, 8, 8, 3, 3);
    }
}

const front = drawMat("car_number", 1120, 228, 0).graphics();
const side = drawMat("car_number_side", 512, 512, 0).graphics();
front.setColor(blue);
front.fillRect(0, 0, 1120, 228);
side.setColor(blue);
side.fillRect(0, 0, 512, 512);
if (direction_heading) {
    text(front, direction_heading, 30, 197, 232, 230, true, white);
    text(front, "号車", 274, 181, 143, 296, true, white);
    text(front, "Car No." + direction_heading, 617, 178, 111, 465, true, white);
    text(side, direction_heading, 22, 448, 522, 468, true, white);
}
