const loweredOffset = -0.7;
const raisedOffset = 0.75;
let pantographOffset = loweredOffset + (raisedOffset - loweredOffset) * train.pantograph_progress;
const wireY = contactWireY(0.0, 4.754709, 6.75);
if (wireY !== undefined) {
    const wireOffset = wireY - 4.754709;
    pantographOffset = Math.min(pantographOffset, Math.max(loweredOffset, wireOffset));
}

function pBone(name, parent, parts, pivotY, pivotZ, rotation) {
    bone(name, parent, parts, 0.0, pivotY, pivotZ, "x", rotation * pantographOffset / raisedOffset);
}

pBone("frontLower", "", ["obj_001_Car_2_Car_2_mesh_0028", "obj_001_Car_2_Car_2_mesh_0030"], 2.925632, 6.156827, 17.55);
pBone("frontUpper", "frontLower", ["obj_001_Car_2_Car_2_mesh_0032", "obj_001_Car_2_Car_2_mesh_0034", "obj_001_Car_2_Car_2_mesh_0036"], 3.369865, 4.92393, -31.66);
pBone("rearLower", "", ["obj_001_Car_2_Car_2_mesh_0029", "obj_001_Car_2_Car_2_mesh_0031"], 2.925632, 7.34317, -17.61);
pBone("rearUpper", "rearLower", ["obj_001_Car_2_Car_2_mesh_0033", "obj_001_Car_2_Car_2_mesh_0035", "obj_001_Car_2_Car_2_mesh_0037"], 3.388545, 8.5689, 31.97);
pBone("contact", "frontUpper", ["obj_001_Car_2_Car_2_mesh_0040", "obj_001_Car_2_Car_2_mesh_0041", "obj_001_Car_2_Car_2_mesh_0042", "obj_001_Car_2_Car_2_mesh_0043", "obj_001_Car_2_Car_2_mesh_0044", "obj_001_Car_2_Car_2_mesh_0045"], 3.94322, 6.63073, 14.11);
