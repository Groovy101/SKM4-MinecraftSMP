package dev.skm4.portal.client;

import net.minecraft.world.phys.Vec3;

record View(Vec3 pos, float yaw, float pitch, float roll, float fov) { Vec3 look() { return Vec3.directionFromRotation(pitch, yaw); } }
