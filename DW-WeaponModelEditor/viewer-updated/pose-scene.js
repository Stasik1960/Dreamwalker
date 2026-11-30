/* ModelBiped coordinates in blocks, looking along -Z. Matrices are postmultiplied as in GL11. */
window.DWPlayerPose = (() => {
  "use strict";

  const pixel = 1 / 16;
  const radians = THREE.MathUtils.degToRad;
  const t = (x, y, z) => new THREE.Matrix4().makeTranslation(x, y, z);
  const s = (x, y, z) => new THREE.Matrix4().makeScale(x, y, z);
  const rx = angle => new THREE.Matrix4().makeRotationX(radians(angle));
  const ry = angle => new THREE.Matrix4().makeRotationY(radians(angle));
  const rz = angle => new THREE.Matrix4().makeRotationZ(radians(angle));

  function box(parent, x, y, z, w, h, d, color) {
    const mesh = new THREE.Mesh(
      new THREE.BoxGeometry(w * pixel, h * pixel, d * pixel),
      new THREE.MeshLambertMaterial({color})
    );
    mesh.position.set((x + w / 2) * pixel, (y + h / 2) * pixel, (z + d / 2) * pixel);
    parent.add(mesh);
  }

  function arm(parent, side) {
    const limb = new THREE.Group();
    const x = side === "right" ? -3 : -1;
    box(limb, x, -2, -2, 4, 7, 4, 0x4d7383);
    box(limb, x, 5, -2, 4, 1, 4, 0x334e65);
    box(limb, x, 6, -2, 4, 4, 4, 0xc79676);
    parent.add(limb);
    return limb;
  }

  function standingPlayer(parent, raised, twoHanded, item) {
    const body = new THREE.Group();
    const scale = 0.9375;
    body.scale.set(-scale, -scale, scale);
    body.position.y = 24 * pixel * scale;
    parent.add(body);
    box(body, -4, 0, -2, 8, 11, 4, 0x456878);
    box(body, -4, 11, -2, 8, 1, 4, 0x354552);
    box(body, -4, -8, -4, 8, 8, 8, 0xc79676);
    box(body, -4.02, -8.05, -4.03, 8.04, 2, 8.06, 0x51423d);
    box(body, -4.02, -6.1, 2.8, 8.04, 4.5, 1.23, 0x51423d);
    for (const eyeX of [-2.8, 1.15]) box(body, eyeX, -4.7, -4.04, 1.65, .85, .08, 0x32404a);
    for (const legX of [-3.9, -0.1]) {
      box(body, legX, 12, -2, 4, 9, 4, 0x37495c);
      box(body, legX, 21, -2.04, 4, 3, 4.04, 0x343a40);
    }
    const left = arm(body, "left");
    left.position.set(5 * pixel, 2 * pixel, 0);
    left.rotation.z = -0.1;
    if (raised && twoHanded) {
      const paired = item && item.startsWith("dwstancesample:tg_akimbo_");
      left.rotation.set(-Math.PI / 2 + (paired ? 0 : .035), paired ? 0 : .96, 0, "ZYX");
    }
    const right = arm(body, "right");
    right.position.set(-5 * pixel, 2 * pixel, 0);
    // ModelBiped at rest with heldItemRight=1 and zero walk/swing, idle phase zero.
    const reading = raised && item === "HandmadeGuns:dw_wildwest_newspaper";
    right.rotation.set(raised ? radians(reading ? -104 : -90) : -Math.PI / 10,
      reading ? radians(-22) : 0, raised ? 0 : .1, "ZYX");
    right.updateWorldMatrix(true, false);
    return right.matrixWorld.clone();
  }

  function iconSurface() {
    // Vanilla ItemRenderer renders the extruded icon in the [0,1] square.
    return t(0, -.3, 0).multiply(s(1.5, 1.5, 1.5))
      .multiply(ry(50)).multiply(rz(335)).multiply(t(-.9375, -.0625, 0));
  }

  function thirdEntry(context, pose) {
    const wrist = standingPlayer(context).multiply(t(-pixel, 7 * pixel, pixel));
    context.userData.wrist = new THREE.Vector3().setFromMatrixPosition(wrist);
    if (pose.kind === "icon") {
      return wrist.multiply(t(.25, .1875, -.1875)).multiply(s(.375, .375, .375))
        .multiply(rz(60)).multiply(rx(-90)).multiply(rz(20)).multiply(iconSurface());
    }
    // HMG requests both BLOCK_3D in RenderPlayer and EQUIPPED_BLOCK in ForgeHooksClient.
    return wrist.multiply(t(0, .1875, -.3125)).multiply(rx(20)).multiply(ry(45))
      .multiply(s(-.375, -.375, .375)).multiply(t(-.5, -.5, -.5));
  }

  function firstEntry(pose) {
    if (pose.kind === "HMGRenderItemGun_U_NEW") {
      // HMGEventZoom.setUp3DView resets the vanilla hand modelview to identity.
      return s(.1, .1, .1);
    }
    const vanilla = t(.56, -.52, -.72).multiply(ry(45)).multiply(s(.4, .4, .4));
    return vanilla.multiply(pose.kind === "icon" ? iconSurface() : t(-.5, -.5, -.5));
  }

  function attach(context, mode, pose, twoHanded, item) {
    if (mode === "third") {
      const wrist = standingPlayer(context, pose === "raised", twoHanded, item).multiply(t(-pixel, 7 * pixel, pixel));
      context.userData.wrist = new THREE.Vector3().setFromMatrixPosition(wrist);
    }
  }

  return {attach};
})();
