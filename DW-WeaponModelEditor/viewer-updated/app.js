(() => {
  "use strict";

  const catalog = window.DW_CATALOG;
  const $ = id => document.getElementById(id);
  const modes = ["model", "firstRelaxed", "firstRaised", "thirdRelaxed", "thirdRaised"];
  const poseKey = () => state.mode === "model" ? "model" : state.mode + (state.pose === "raised" ? "Raised" : "Relaxed");
  const groups = [
    {key: "position", title: "Смещение", unit: "по осям", initial: 0, step: 0.1},
    {key: "rotation", title: "Поворот", unit: "градусы", initial: 0, step: 5},
    {key: "scale", title: "Размер", unit: "масштаб", initial: 1, step: 0.05}
  ];
  const state = {selected: null, mode: "model", pose: "relaxed", pack: "all", edits: {}, assetCache: new Map(), loading: new Map(), selectionSerial: 0};
  const storageKey = "dw-weapon-editor-v2:" + (catalog && catalog.catalogId || "unknown");
  let scene, renderer, camera, content, context, modelWrapper, viewMount, viewAdjustment, orbit;
  let storageAvailable = true;
  let toastTimer;

  function toast(message) {
    const el = $("toast");
    el.textContent = message;
    el.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { el.hidden = true; }, 3200);
  }

  function finiteTriple(value, fallback) {
    return Array.from({length: 3}, (_, i) => {
      const n = value && Number(value[i]);
      return Number.isFinite(n) ? n : fallback;
    });
  }

  function initialTransforms(item) {
    const result = {};
    for (const mode of modes) {
      const original = {};
      result[mode] = {
        position: finiteTriple(original.position, 0),
        rotation: finiteTriple(original.rotation, 0),
        scale: finiteTriple(original.scale, 1)
      };
    }
    return result;
  }

  function loadDraft() {
    try {
      const raw = localStorage.getItem(storageKey);
      if (!raw) return;
      const draft = JSON.parse(raw);
      if (!draft || draft.catalogId !== catalog.catalogId || !draft.edits || typeof draft.edits !== "object") return;
      for (const item of catalog.items) {
        const stored = draft.edits[item.id];
        if (!stored || stored.digest !== item.digest) continue;
        const transforms = initialTransforms(item);
        for (const mode of modes) {
          const modeData = stored.transforms && stored.transforms[mode];
          if (!modeData) continue;
          for (const group of groups) transforms[mode][group.key] = finiteTriple(modeData[group.key], group.initial);
        }
        state.edits[item.id] = {digest: item.digest, remove: stored.remove === true, transforms};
      }
    } catch (_) {
      storageAvailable = false;
      $("draft-status").textContent = "Черновик в этом браузере недоступен";
    }
  }

  function persist() {
    if (!storageAvailable) return;
    try {
      localStorage.setItem(storageKey, JSON.stringify({catalogId: catalog.catalogId, edits: state.edits}));
      $("draft-status").textContent = "Черновик сохранён";
    } catch (_) {
      storageAvailable = false;
      $("draft-status").textContent = "Черновик недоступен · скачайте изменения";
      toast("Браузер не сохранил черновик. Скачайте изменения.");
    }
  }

  function getEdit(item) {
    if (!state.edits[item.id]) {
      state.edits[item.id] = {digest: item.digest, remove: false, transforms: initialTransforms(item)};
    }
    return state.edits[item.id];
  }

  function modified(item) {
    const edit = state.edits[item.id];
    return !!edit && (edit.remove || JSON.stringify(edit.transforms) !== JSON.stringify(initialTransforms(item)));
  }

  function redrawList() {
    const query = $("search").value.trim().toLocaleLowerCase("ru");
    const pack = state.pack;
    const filter = $("state-filter").value;
    const list = $("list");
    list.replaceChildren();
    let visible = 0;
    for (const item of catalog.items) {
      const edit = state.edits[item.id];
      const packName = String(item.pack || "").toLowerCase();
      const category = item.origin === "kmrp" ? "kmrp" : /дикий|wild.?west/i.test(packName) ? "west" : /tech.?guns/i.test(packName) ? "tech" : /handmade|hmg/i.test(packName) ? "hmg" : "other";
      if (pack !== "all" && category !== pack) continue;
      if (filter === "removed" && !(edit && edit.remove)) continue;
      if (filter === "changed" && !modified(item)) continue;
      if (query && ![item.name, item.pack, item.id].some(text => String(text || "").toLocaleLowerCase("ru").includes(query))) continue;
      visible++;
      const button = document.createElement("button");
      button.className = "model-row" + (state.selected === item ? " selected" : "");
      button.setAttribute("role", "option");
      button.setAttribute("aria-selected", state.selected === item ? "true" : "false");
      const icon = document.createElement("span");
      icon.className = "model-icon";
      icon.textContent = "◈";
      const info = document.createElement("span");
      info.className = "model-info";
      const name = document.createElement("span");
      name.className = "model-name";
      name.textContent = item.name || item.id;
      const packLabel = document.createElement("span");
      packLabel.className = "model-pack";
      packLabel.textContent = (item.pack || "Без набора") + (item.assetKind === "missing" ? " · нет модели" : item.assetKind === "reference" ? " · плоский референс" : item.assetKind === "sprite" ? " · спрайт" : "");
      info.append(name, packLabel);
      const indicator = document.createElement("span");
      indicator.className = "model-indicator";
      indicator.title = edit && edit.remove ? "Помечена на удаление" : modified(item) ? "Изменена" : "";
      indicator.textContent = edit && edit.remove ? "×" : modified(item) ? "•" : "";
      button.append(icon, info, indicator);
      button.addEventListener("click", () => selectItem(item));
      list.append(button);
    }
    $("item-count").textContent = visible + " / " + catalog.items.length;
    $("list-empty").hidden = visible !== 0;
  }

  function makeFields() {
    const container = $("transform-fields");
    for (const group of groups) {
      const section = document.createElement("section");
      section.className = "field-group";
      const head = document.createElement("div");
      head.className = "field-head";
      const title = document.createElement("strong");
      title.textContent = group.title;
      const unit = document.createElement("span");
      unit.textContent = group.unit;
      head.append(title, unit);
      const fields = document.createElement("div");
      fields.className = "fields";
      ["X", "Y", "Z"].forEach((axis, index) => {
        const wrapper = document.createElement("div");
        wrapper.className = "field";
        const label = document.createElement("label");
        const id = group.key + "-" + index;
        label.htmlFor = id;
        label.textContent = axis;
        const input = document.createElement("input");
        input.id = id;
        input.type = "number";
        input.step = String(group.step);
        input.disabled = true;
        input.addEventListener("change", () => {
          if (!state.selected) return;
          const number = Number(input.value);
          if (input.value === "" || !Number.isFinite(number) || Math.abs(number) > 100000) {
            syncFields();
            toast("Введите число от −100000 до 100000");
            return;
          }
          getEdit(state.selected).transforms[poseKey()][group.key][index] = number;
          persist();
          applyTransforms();
          redrawList();
          updateSelection();
        });
        wrapper.append(label, input);
        fields.append(wrapper);
      });
      section.append(head, fields);
      container.append(section);
    }
  }

  function syncFields() {
    const hasSelection = !!state.selected;
    for (const group of groups) {
      const values = hasSelection ? getEdit(state.selected).transforms[poseKey()][group.key] : [0, 0, 0];
      values.forEach((value, i) => {
        const input = $(group.key + "-" + i);
        input.disabled = !hasSelection;
        input.value = hasSelection ? String(value) : "";
      });
    }
    $("reset-mode").disabled = !hasSelection;
    const labels = {
      model: "Положение при отдельном просмотре модели.",
      first: "Неподвижная камера на уровне глаз.",
      third: "Положение предмета в правой руке игрока."
    };
    $("context-help").textContent = labels[state.mode] + (state.mode === "model" ? "" : state.pose === "raised" ? " Поднято." : " Опущено.");
  }

  function updateSelection() {
    const item = state.selected;
    $("item-name").textContent = item ? item.name || item.id : "Просмотр модели";
    $("item-pack").textContent = item ? item.pack || "БЕЗ НАБОРА" : "ВЫБЕРИТЕ МОДЕЛЬ";
    $("remove").disabled = !item;
    const isRemoved = item && getEdit(item).remove;
    $("remove").classList.toggle("marked", !!isRemoved);
    $("remove").textContent = isRemoved ? "Отменить удаление" : "Пометить на удаление";
    $("selection-status").textContent = isRemoved ? "Помечена на удаление" : item && modified(item) ? "Изменена" : "";
    $("source").textContent = item ? (item.sourceLabel || item.sourceId || "") : "";
    const warning = item && (item.assetKind === "missing" ? "Исходная 3D-модель отсутствует; её можно пометить на удаление." : item.assetKind === "reference" ? "Плоский референс: исходная 3D-модель отсутствует." : item.assetKind === "sprite" ? "Предпросмотр спрайта, не исходная объёмная модель." : "");
    $("warning").hidden = !warning;
    $("warning").textContent = warning ? String(warning) : "";
    syncFields();
  }

  function makeRenderer() {
    if (!window.THREE) throw new Error("Не загружен модуль просмотра");
    scene = new THREE.Scene();
    camera = new THREE.PerspectiveCamera(38, 1, 0.001, 1000000);
    renderer = new THREE.WebGLRenderer({antialias: true, alpha: true});
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    if ("outputColorSpace" in renderer && THREE.SRGBColorSpace) renderer.outputColorSpace = THREE.SRGBColorSpace;
    $("viewport").append(renderer.domElement);
    scene.add(new THREE.HemisphereLight(0xffffff, 0x607080, 2));
    const light = new THREE.DirectionalLight(0xffffff, 1.4);
    light.position.set(1, 3, 4);
    scene.add(light);
    content = new THREE.Group();
    context = new THREE.Group();
    scene.add(content, context);
    modelWrapper = new THREE.Group();
    viewMount = new THREE.Group();
    viewMount.matrixAutoUpdate = false;
    viewAdjustment = new THREE.Group();
    viewAdjustment.matrixAutoUpdate = false;
    content.add(viewMount);
    viewMount.add(viewAdjustment);
    viewAdjustment.add(modelWrapper);
    orbit = {target: new THREE.Vector3(), radius: 5, theta: 0.8, phi: 1.1};
    let drag = null;
    renderer.domElement.addEventListener("pointerdown", event => {
      if (event.button !== 0 || state.mode === "first") return;
      drag = {x: event.clientX, y: event.clientY};
      renderer.domElement.setPointerCapture(event.pointerId);
    });
    renderer.domElement.addEventListener("pointermove", event => {
      if (!drag || state.mode === "first") return;
      orbit.theta -= (event.clientX - drag.x) * 0.009;
      orbit.phi = Math.max(0.03, Math.min(Math.PI - 0.03, orbit.phi + (event.clientY - drag.y) * 0.009));
      drag = {x: event.clientX, y: event.clientY};
      updateCamera();
    });
    const endDrag = () => { drag = null; };
    renderer.domElement.addEventListener("pointerup", endDrag);
    renderer.domElement.addEventListener("pointercancel", endDrag);
    renderer.domElement.addEventListener("wheel", event => {
      event.preventDefault();
      if (state.mode === "first") return;
      orbit.radius = Math.max(0.002, Math.min(100000, orbit.radius * Math.exp(event.deltaY * 0.001)));
      updateCamera();
    }, {passive: false});
    const resize = () => {
      const area = $("viewport");
      if (!area.clientWidth || !area.clientHeight) return;
      renderer.setSize(area.clientWidth, area.clientHeight, false);
      camera.aspect = area.clientWidth / area.clientHeight;
      camera.updateProjectionMatrix();
      renderer.render(scene, camera);
    };
    if (window.ResizeObserver) new ResizeObserver(resize).observe($("viewport"));
    else window.addEventListener("resize", resize);
    resize();
  }

  function updateCamera() {
    const r = orbit.radius;
    camera.position.set(
      orbit.target.x + r * Math.sin(orbit.phi) * Math.sin(orbit.theta),
      orbit.target.y + r * Math.cos(orbit.phi),
      orbit.target.z + r * Math.sin(orbit.phi) * Math.cos(orbit.theta)
    );
    camera.lookAt(orbit.target);
    camera.near = Math.max(0.001, r / 1000);
    camera.far = Math.max(100, r * 1000);
    camera.updateProjectionMatrix();
    renderer.render(scene, camera);
  }

  function disposeGroup(group) {
    for (const child of [...group.children]) {
      child.traverse(obj => {
        if (obj.geometry) obj.geometry.dispose();
        const materials = obj.material ? [].concat(obj.material) : [];
        materials.forEach(material => {
          if (material.map) material.map.dispose();
          material.dispose();
        });
      });
      group.remove(child);
    }
  }

  function transformMatrix(value) {
    const angles = value.rotation.map(THREE.MathUtils.degToRad);
    const rotation = new THREE.Quaternion().setFromEuler(new THREE.Euler(...angles, "XYZ"));
    return new THREE.Matrix4().compose(
      new THREE.Vector3(...value.position), rotation, new THREE.Vector3(...value.scale)
    );
  }

  function updatePose() {
    disposeGroup(context);
    DWPlayerPose.attach(context, state.mode, state.pose, !!state.selected.twoHanded, state.selected.sourceId);
    viewMount.matrix.identity();
    viewAdjustment.matrix.identity();
    modelWrapper.matrix.identity();
    content.updateMatrixWorld(true);
    if (state.mode !== "model") {
      const matrix = state.selected.poseMatrices && state.selected.poseMatrices[poseKey()];
      if (Array.isArray(matrix) && matrix.length === 16 && matrix.every(Number.isFinite)) {
        viewMount.matrix.fromArray(matrix);
      } else {
        // Fit unplaced geometry into a visible hand-sized volume, preserving aspect ratio.
        const bounds = new THREE.Box3().setFromObject(modelWrapper);
        if (!bounds.isEmpty()) {
          const size = bounds.getSize(new THREE.Vector3());
          const center = bounds.getCenter(new THREE.Vector3());
          const scale = .65 / Math.max(size.x, size.y, size.z, .00001);
          const anchor = state.mode === "first" ? [.30, -.28, -.8] : [.32, .85, -.35];
          viewMount.matrix.makeTranslation(...anchor).multiply(new THREE.Matrix4().makeScale(scale, scale, scale)).multiply(new THREE.Matrix4().makeTranslation(-center.x, -center.y, -center.z));
        }
      }
    }
    viewMount.matrixWorldNeedsUpdate = true;
  }

  function applyTransforms() {
    if (!state.selected || !renderer) return;
    const transforms = getEdit(state.selected).transforms;
    modelWrapper.matrixAutoUpdate = false;
    modelWrapper.matrix.identity();
    modelWrapper.matrixWorldNeedsUpdate = true;
    viewAdjustment.matrix.copy(transformMatrix(transforms[poseKey()]));
    viewAdjustment.matrixWorldNeedsUpdate = true;
    renderer.render(scene, camera);
  }

  function frameScene() {
    if (!renderer || !state.selected) return;
    if (state.mode === "first") {
      camera.fov = 85;
      camera.near = .01;
      camera.far = 256;
      camera.position.set(0, 0, 0);
      camera.quaternion.identity();
      camera.updateProjectionMatrix();
      renderer.render(scene, camera);
      return;
    }
    camera.fov = 38;
    if (state.mode === "third") {
      orbit.target.set(0, 0.77, -0.12);
      orbit.radius = 4.15;
      orbit.theta = 2.42;
      orbit.phi = 1.42;
    } else {
      const bounds = new THREE.Box3().setFromObject(content);
      if (bounds.isEmpty()) return;
      bounds.getCenter(orbit.target);
      const size = bounds.getSize(new THREE.Vector3());
      orbit.radius = Math.max(size.x, size.y, size.z, .001) * 2.4;
      orbit.theta = .8;
      orbit.phi = 1.15;
    }
    updateCamera();
  }

  function addParts(data) {
    disposeGroup(modelWrapper);
    const parts = Array.isArray(data.parts) ? data.parts : [];
    for (const part of parts) {
      if (!part || !Array.isArray(part.positions) || part.positions.length < 9 || part.positions.length % 9 !== 0) continue;
      const geometry = new THREE.BufferGeometry();
      geometry.setAttribute("position", new THREE.Float32BufferAttribute(part.positions, 3));
      if (Array.isArray(part.uv) && part.uv.length === part.positions.length / 3 * 2) geometry.setAttribute("uv", new THREE.Float32BufferAttribute(part.uv, 2));
      if (Array.isArray(part.normals) && part.normals.length === part.positions.length) geometry.setAttribute("normal", new THREE.Float32BufferAttribute(part.normals, 3));
      else geometry.computeVertexNormals();
      const properties = {color: part.color == null ? 0xffffff : part.color, side: THREE.DoubleSide};
      const material = new THREE.MeshLambertMaterial(properties);
      if (part.texture) {
        const texture = new THREE.TextureLoader().load((window.DW_TEXTURES || {})[part.texture] || part.texture, () => renderer.render(scene, camera), undefined, () => toast("Не удалось загрузить текстуру"));
        texture.magFilter = THREE.NearestFilter;
        texture.minFilter = THREE.NearestFilter;
        if (THREE.SRGBColorSpace) texture.colorSpace = THREE.SRGBColorSpace;
        material.map = texture;
        material.transparent = true;
        material.alphaTest = 0.1;
        material.needsUpdate = true;
      }
      modelWrapper.add(new THREE.Mesh(geometry, material));
    }
    if (!modelWrapper.children.length) throw new Error("В файле модели нет доступной геометрии");
  }

  window.DW_ASSET = function(id, data) {
    const pending = state.loading.get(id);
    if (!pending) return;
    state.assetCache.set(id, data);
    if (state.assetCache.size > 8) {
      state.assetCache.delete(state.assetCache.keys().next().value);
    }
    clearTimeout(pending.timer);
    pending.script.remove();
    state.loading.delete(id);
    pending.resolve(data);
  };

  function loadAsset(item) {
    const assetId = item.assetId || item.id;
    if (state.assetCache.has(assetId)) return Promise.resolve(state.assetCache.get(assetId));
    if (!item.asset) return Promise.reject(new Error("Для этой модели пока нет данных для просмотра"));
    if (state.loading.has(assetId)) return state.loading.get(assetId).promise;
    let resolve, reject;
    const promise = new Promise((yes, no) => { resolve = yes; reject = no; });
    const script = document.createElement("script");
    const timer = setTimeout(() => {
      state.loading.delete(assetId);
      script.remove();
      reject(new Error("Не удалось загрузить данные модели"));
    }, 15000);
    state.loading.set(assetId, {promise, resolve, reject, timer, script});
    script.onerror = () => {
      clearTimeout(timer);
      state.loading.delete(assetId);
      script.remove();
      reject(new Error("Не удалось открыть файл модели"));
    };
    script.src = item.asset;
    document.head.append(script);
    return promise;
  }

  async function selectItem(item) {
    state.selected = item;
    const serial = ++state.selectionSerial;
    redrawList();
    updateSelection();
    if (!renderer) return;
    disposeGroup(modelWrapper);
    disposeGroup(context);
    renderer.render(scene, camera);
    $("loading").hidden = false;
    $("loading").textContent = "Загружаем модель…";
    try {
      const data = await loadAsset(item);
      if (serial !== state.selectionSerial) return;
      if (data) addParts(data);
      updatePose();
      applyTransforms();
      frameScene();
      $("loading").hidden = true;
    } catch (error) {
      if (serial !== state.selectionSerial) return;
      $("loading").textContent = error.message || "Не удалось открыть модель";
    }
  }

  function setMode(mode) {
    state.mode = mode;
    document.querySelectorAll("[data-mode]").forEach(button => button.classList.toggle("active", button.dataset.mode === mode));
    $("mode-label").textContent = {model: "МОДЕЛЬ", first: "ОТ ПЕРВОГО ЛИЦА", third: "ОТ ТРЕТЬЕГО ЛИЦА"}[mode];
    const fixedCamera = mode === "first";
    $("frame").hidden = fixedCamera;
    $("wrist").hidden = mode !== "third";
    $("frame").textContent = mode === "third" ? "Игрок целиком" : "В центр";
    document.querySelector(".view-hint").hidden = fixedCamera;
    $("viewport").classList.toggle("fixed-camera", fixedCamera);
    if (state.selected) selectItem(state.selected);
  }

  function download() {
    const entries = catalog.items.filter(modified).map(item => {
      const edit = getEdit(item);
      return {id: item.id, digest: item.digest, origin: item.origin, sourceId: item.sourceId || null, remove: edit.remove, transforms: edit.transforms};
    });
    const result = {schema: "dw-weapon-edits-v2", catalogId: catalog.catalogId, entries};
    const url = URL.createObjectURL(new Blob([JSON.stringify(result, null, 2) + "\n"], {type: "application/json;charset=utf-8"}));
    const link = document.createElement("a");
    link.href = url;
    link.download = "dw-weapon-edits.json";
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    toast(entries.length ? "Файл изменений скачан" : "Скачан файл без изменений");
  }

  function start() {
    if (!catalog || !Array.isArray(catalog.items)) {
      $("loading").textContent = "Не найден каталог моделей";
      return;
    }
    loadDraft();
    makeFields();
    ["search", "state-filter"].forEach(id => $(id).addEventListener(id === "search" ? "input" : "change", redrawList));
    document.querySelectorAll("[data-pack]").forEach(button => button.addEventListener("click", () => {
      state.pack = button.dataset.pack;
      document.querySelectorAll("[data-pack]").forEach(tab => tab.classList.toggle("active", tab === button));
      redrawList();
    }));
    document.querySelectorAll("[data-pose]").forEach(button => button.addEventListener("click", () => {
      state.pose = button.dataset.pose;
      document.querySelectorAll("[data-pose]").forEach(tab => tab.classList.toggle("active", tab === button));
      if (state.selected) selectItem(state.selected);
    }));
    document.querySelectorAll("[data-mode]").forEach(button => button.addEventListener("click", () => setMode(button.dataset.mode)));
    $("frame").addEventListener("click", frameScene);
    $("wrist").addEventListener("click", () => {
      if (state.mode !== "third" || !context.userData.wrist) return;
      orbit.target.copy(context.userData.wrist);
      orbit.radius = 1.45;
      updateCamera();
    });
    $("remove").addEventListener("click", () => {
      if (!state.selected) return;
      const edit = getEdit(state.selected);
      edit.remove = !edit.remove;
      persist();
      updateSelection();
      redrawList();
    });
    $("reset-mode").addEventListener("click", () => {
      if (!state.selected) return;
      getEdit(state.selected).transforms[poseKey()] = initialTransforms(state.selected)[poseKey()];
      persist();
      syncFields();
      applyTransforms();
      redrawList();
      updateSelection();
    });
    $("export").addEventListener("click", download);
    try {
      makeRenderer();
    } catch (error) {
      $("loading").textContent = "Не удалось запустить 3D-просмотр. Проверьте поддержку WebGL в браузере.";
    }
    redrawList();
    syncFields();
    if (catalog.items.length) selectItem(catalog.items[0]);
  }

  start();
})();
