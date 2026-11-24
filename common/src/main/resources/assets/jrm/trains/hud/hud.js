const latinFont = new Font("SansSerif", Font.PLAIN, 1);
const HUD_CORNER_RADIUS = 15;

var showSchedule = Number(train.has_next_stop) > 0;
var w = showSchedule ? 711 : 482;
var mainH = 64;
var tallH = 86;
var margin = 12;
var hudScale = Math.min(0.8, (width - margin * 2) / w, (height - margin * 2) / tallH);
var hudTransform = graphics.getTransform();
graphics.scale(hudScale, hudScale);

var x = (width - margin) / hudScale - w;
var y = margin / hudScale;
var rightW = 128;
var rightX = x + w - rightW;
var heightTransX = rightX - 10;
var gap = 6;
var blockH = mainH - gap * 2;
var bx = x + gap;
var by = y + gap;

function color(r, g, b, a) {
    return new Color(r / 255.0, g / 255.0, b / 255.0, a / 255.0);
}

/* Background Start */
graphics.setColor(color(18, 18, 18, 255));
graphics.fillRoundRect(x, y, w - rightW + 20, mainH, HUD_CORNER_RADIUS, HUD_CORNER_RADIUS); // Main area
graphics.fillRoundRect(rightX+(rightW/2)-20, y, (rightW/2)+20, tallH, HUD_CORNER_RADIUS, HUD_CORNER_RADIUS); // Right-most area

// Height transition slope shape
let p2d = new Path2D.Double();
p2d.moveTo(heightTransX, y+mainH);
p2d.curveTo(heightTransX, y+mainH, heightTransX+3,y+mainH, heightTransX+6,y+mainH+3);

p2d.lineTo(heightTransX + 20, y+tallH-3);
p2d.curveTo(heightTransX + 21, y+tallH-1.25, heightTransX+26.5,y+tallH, heightTransX+28,y+tallH);

p2d.lineTo(heightTransX + (rightW/2), y+tallH);
p2d.lineTo(heightTransX + (rightW/2), y);
p2d.lineTo(heightTransX, y);
p2d.closePath();
graphics.fill(p2d);

/* Background End */

// Pantograph
graphics.setColor(color(38, 38, 38, 255));
graphics.fillRoundRect(bx, by, 64, blockH, 6, 6);

if (state.pantographUp == null) {
    state.pantographUp = readImg("jrm:trains/hud/pantograph_up.png");
    state.pantographDown = readImg("jrm:trains/hud/pantograph_down.png");
}

var pantographIcon = Number(train.consist_pantograph_raised) > 0 ? state.pantographUp : state.pantographDown;
graphics.drawImage(pantographIcon, bx + 15, by + 4, 34, 29, null);

graphics.setFont(latinFont.deriveFont(Font.PLAIN, 11));
var metrics = graphics.getFontMetrics();
var ampsText = Number(train.line_current_a).toFixed(2) + " Amps";
graphics.setColor(color(242, 242, 242, 255));
graphics.drawString(ampsText, bx + (64 - metrics.stringWidth(ampsText)) / 2, by + 44);

bx += 70;
graphics.setColor(color(38, 38, 38, 255));
graphics.fillRoundRect(bx, by, 100, blockH, 6, 6);

// Current Speed & Speed Limits
graphics.setFont(latinFont.deriveFont(Font.PLAIN, 14));
metrics = graphics.getFontMetrics();
var speedText = Number(train.speed_kmh).toFixed(1) + " km/h";
graphics.setColor(color(242, 242, 242, 255));
graphics.drawString(speedText, bx + (100 - metrics.stringWidth(speedText)) / 2, by + 20);

graphics.setColor(color(201, 201, 201, 255));
graphics.fillRoundRect(bx + 15, by + 26, 70, 2, 1, 1);

graphics.setFont(latinFont.deriveFont(Font.PLAIN, 14));
metrics = graphics.getFontMetrics();
var speedLimit = Number(train.current_speed_limit);
var speedLimitText = speedLimit > 0 ? speedLimit.toFixed(1) + " km/h" : "No limit";
graphics.setColor(color(235, 160, 86, 255));
graphics.drawString(speedLimitText, bx + (100 - metrics.stringWidth(speedLimitText)) / 2, by + 44);

bx += 106;
graphics.setColor(color(38, 38, 38, 255));
graphics.fillRoundRect(bx, by, 40, blockH, 6, 6);

// Forward Reverser (Active)
var reverserTop = by + (blockH - 40) / 2;
var reverser = Math.round(Number(train.reverser));
var inactive = color(255, 255, 255, 70);
var shape = new Path2D.Double();
shape.moveTo(bx + 6, reverserTop + 7);
shape.lineTo(bx + 20, reverserTop);
shape.lineTo(bx + 34, reverserTop + 7);
shape.closePath();
graphics.setPaint(new LinearGradientPaint(bx, reverserTop, bx, reverserTop + 7, [0.0, 1.0], [reverser > 0 ? color(14, 212, 54, 255) : inactive, reverser > 0 ? color(14, 212, 54, 180) : inactive]));
graphics.fill(shape);

// Backward Reverser (Inactive)
var shape = new Path2D.Double();
shape.moveTo(bx + 6, reverserTop + 33);
shape.lineTo(bx + 20, reverserTop + 40);
shape.lineTo(bx + 34, reverserTop + 33);
shape.closePath();
graphics.setPaint(new LinearGradientPaint(bx, reverserTop + 33, bx, reverserTop + 40, [0.0, 1.0], [reverser < 0 ? color(235, 80, 80, 180) : inactive, reverser < 0 ? color(235, 80, 80, 255) : inactive]));
graphics.fill(shape);

// Reverser text
graphics.setFont(latinFont.deriveFont(Font.PLAIN, 11));
metrics = graphics.getFontMetrics();
var reverserLabel = reverser > 0 ? "FWD" : reverser < 0 ? "REV" : "N";
graphics.setColor(color(242, 242, 242, 255));
graphics.drawString(reverserLabel, bx + (40 - metrics.stringWidth(reverserLabel)) / 2, reverserTop + 24);
// REV
// N

// Power & Brake Handle
bx += 46;
graphics.setColor(color(38, 38, 38, 255));
graphics.fillRoundRect(bx, by, 40, blockH, 6, 6);

graphics.setFont(latinFont.deriveFont(Font.PLAIN, 18));
metrics = graphics.getFontMetrics();
var throttle = Math.round(Number(train.throttle_notch));
var emergencyBrake = Math.round(Number(train.emergency_brake_notch));
var handleLabel = throttle > 0 ? "P" + throttle : throttle < 0 ? (throttle <= emergencyBrake ? "EB" : "B" + -throttle) : "N";
graphics.setColor(throttle > 0 ? color(23, 165, 211, 255) : throttle < 0 ? (throttle <= emergencyBrake ? color(235, 80, 80, 255) : color(235, 160, 86, 255)) : color(242, 242, 242, 255));
graphics.drawString(handleLabel, bx + (40 - metrics.stringWidth(handleLabel)) / 2, by + 33);

// ATS Status
bx += 46;
graphics.setColor(color(38, 38, 38, 255));
graphics.fillRoundRect(bx, by, 68, blockH, 6, 6);

graphics.setFont(latinFont.deriveFont(Font.PLAIN, 14));
metrics = graphics.getFontMetrics();
var atsBaseY = by + (blockH - metrics.getHeight() * 2) / 2 + metrics.getAscent();
var atsState = Math.round(Number(train.ats_state));
var atsType = String(train.ats_type).replace(/[-_]/g, " ");
var atsStatus = atsState == 2 || atsState == 5 ? "EMG" : atsState == 1 || atsState == 3 ? "WARN" : atsState == 4 ? "SRV" : atsState == 6 ? "ACK" : "OK";
graphics.setColor(color(242, 242, 242, 255));
graphics.drawString(atsType, bx + (68 - metrics.stringWidth(atsType)) / 2, atsBaseY);

metrics = graphics.getFontMetrics();
graphics.setColor(atsState == 2 || atsState == 5 ? color(235, 80, 80, 255) : atsState == 1 || atsState == 3 || atsState == 4 ? color(235, 160, 86, 255) : color(65, 160, 119, 255));
graphics.drawString(atsStatus, bx + (68 - metrics.stringWidth(atsStatus)) / 2, atsBaseY + metrics.getHeight());

if (showSchedule) {
// Next Stop
bx += 80;
graphics.setColor(color(77, 77, 77, 235));
graphics.fillRoundRect(bx, by + 9, 2, 34, 1, 1);

bx += 14;
var nextW = rightX - gap - bx;
graphics.setColor(color(38, 38, 38, 255));
graphics.fillRoundRect(bx, by, nextW, blockH, 6, 6);

shape = new Path2D.Double();
shape.moveTo(bx + 90, by);
shape.lineTo(bx + 118, by);
shape.lineTo(bx + 134, by + blockH / 2);
shape.lineTo(bx + 118, by + blockH);
shape.lineTo(bx + 90, by + blockH);
shape.closePath();
graphics.setPaint(new LinearGradientPaint(bx + 90, by, bx + 134, by, [0.0, 1.0], [color(42, 42, 42, 105), color(69, 69, 69, 150)]));
graphics.fill(shape);

var tx = bx + 6;
graphics.setFont(latinFont.deriveFont(Font.PLAIN, 10));
graphics.setColor(color(89, 89, 89, 255));
graphics.drawString("Next Stop", tx, by + 15);

graphics.setFont(latinFont.deriveFont(Font.PLAIN, 13));
graphics.setColor(color(242, 242, 242, 255));
var station = String(train.target_station_name);
var platform = String(train.target_platform);
var targetName = station.length > 0 && platform.length > 0 ? station + " - " + platform : station.length > 0 ? station : platform;
graphics.drawString(targetName, tx, by + 30);

metrics = graphics.getFontMetrics();
var distance = Number(train.remaining_distance);
var dist = isFinite(distance) ? Math.round(Math.max(0, distance)) + "m " : "";
var distW = metrics.stringWidth(dist);
var scheduled = Number(train.target_scheduled_arrival_time_ms);
var scheduledDate = scheduled > 0 ? new Date(scheduled) : null;
var scheduledText = scheduledDate == null ? "" : "- " + ("0" + scheduledDate.getHours()).slice(-2) + ":" + ("0" + scheduledDate.getMinutes()).slice(-2) + ":" + ("0" + scheduledDate.getSeconds()).slice(-2);
graphics.setColor(color(98, 194, 105, 255));
graphics.drawString(dist, tx, by + 45);
graphics.setColor(color(154, 154, 154, 255));
graphics.drawString(scheduledText, tx + distW, by + 45);
}

// Run Info (Right-Most)
var ry = y + gap;
graphics.setFont(latinFont.deriveFont(Font.PLAIN, 14));
metrics = graphics.getFontMetrics();
var destinationStation = String(train.destination_station_name);
var destinationPlatform = String(train.destination_platform);
var destination = showSchedule ? (destinationStation.length > 0 ? destinationStation : destinationPlatform) : "Free Drive";
graphics.setColor(color(242, 242, 242, 255));
graphics.drawString(destination, rightX + (rightW - metrics.stringWidth(destination)) / 2, ry + 16);

var buttonW = 100;
var buttonH = 10;
var buttonGap = 2;
var buttonX = rightX + (rightW - buttonW) / 2;
var buttonY = ry + 26;

var serviceBg = Number(train.service_background_color) | 0;
graphics.setColor(color((serviceBg >> 16) & 255, (serviceBg >> 8) & 255, serviceBg & 255, 255));
graphics.fillRoundRect(buttonX, buttonY, buttonW, buttonH, 4, 4);
graphics.fillRect(buttonX, buttonY + buttonH - 4, buttonW, 4);
graphics.fillRoundRect(buttonX, buttonY + buttonH + buttonGap, buttonW, buttonH, 4, 4);
graphics.fillRect(buttonX, buttonY + buttonH + buttonGap, buttonW, 4);

graphics.setFont(latinFont.deriveFont(Font.PLAIN, 14));
metrics = graphics.getFontMetrics();
var serviceType = String(train.service_type);
var serviceText = Number(train.service_text_color) | 0;
graphics.setColor(color((serviceText >> 16) & 255, (serviceText >> 8) & 255, serviceText & 255, 255));
graphics.drawString(serviceType, buttonX + (buttonW - metrics.stringWidth(serviceType)) / 2, buttonY + 16);

// Clock
graphics.setFont(latinFont.deriveFont(Font.PLAIN, 18));
metrics = graphics.getFontMetrics();
var now = new Date();
var clock = ("0" + now.getHours()).slice(-2) + ":" + ("0" + now.getMinutes()).slice(-2) + ":" + ("0" + now.getSeconds()).slice(-2);
var iconW = 14;
var iconGap = 3;
var clockW = iconW + iconGap + metrics.stringWidth(clock);
var clockX = rightX + (rightW - clockW) / 2;
var clockY = buttonY + buttonH * 2 + buttonGap + 5;
var clockH = y + tallH - clockY - 6;
var clockBase = clockY + (clockH - metrics.getHeight()) / 2 + metrics.getAscent();
graphics.setColor(color(242, 242, 242, 255));
if (state.clockIcon == null) {
    state.clockIcon = readImg("jrm:trains/hud/clock.png");
}

graphics.drawImage(state.clockIcon, clockX, clockBase - iconW, iconW, iconW, null);
graphics.drawString(clock, clockX + iconW + iconGap, clockBase);
graphics.setTransform(hudTransform);