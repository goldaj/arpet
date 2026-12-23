// Planche d'inspection du rendu courant. Depuis la racine du dépôt, avec Node et JDK 17.
// Seuls des fichiers temporaires sont produits. Aucune dépendance npm ou Android.
import fs from "node:fs";
import path from "node:path";
import os from "node:os";
import { execFileSync } from "node:child_process";
import { pathToFileURL } from "node:url";

const root = fs.mkdtempSync(path.join(os.tmpdir(), "arpet-planche-"));
const render = "app/src/main/java/fr/arpet/app/render/";
const exporter = path.join(root, "Export.java");
fs.writeFileSync(
  exporter,
  `package fr.arpet.app.render;
import java.nio.*;
import java.util.Base64;
public class Export {
  static void dump(String path,float[] a) {
    var b=ByteBuffer.allocate(a.length*4).order(ByteOrder.LITTLE_ENDIAN);
    b.asFloatBuffer().put(a);
    System.out.println(path+" "+Base64.getEncoder().encodeToString(b.array()));
  }
  public static void main(String[] args) {
    for(var q:FurQuality.values()){
      float[] coat=FurGeometry.generate(q);
      dump(q.name(),coat);
      var body=PetArt.body(coat);
      dump(q.name()+"_body",new float[]{body.sx(),body.sy(),body.sz(),body.sole(0),body.bottom()});
    }
    dump("eye",PetArt.globe());
    dump("dimensions",new float[]{PetArt.EYE_X,PetArt.EYE_Y,PetArt.EYE_Z,
      PetArt.EYE_WIDTH,PetArt.EYE_HEIGHT,PetArt.EYE_DEPTH,PetArt.EYE_YAW,PetArt.EYE_PITCH});
    for(String src:new String[]{PetArt.VERTEX,PetArt.FRAGMENT,PetArt.SHADOW_VERTEX,PetArt.SHADOW_FRAGMENT}){
      System.out.println("shader "+Base64.getEncoder().encodeToString(src.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
  }
}`,
);
execFileSync("javac", [
  "--release",
  "17",
  "-encoding",
  "UTF-8",
  "-d",
  root,
  exporter,
  render + "FurGeometry.java",
  render + "FurQuality.java",
  render + "PetArt.java",
]);
const data = execFileSync("java", ["-cp", root, "fr.arpet.app.render.Export"], {
  encoding: "utf8",
  maxBuffer: 16 * 1024 * 1024,
});
const parts = [],
  meshes = {};
for (const line of data.trim().split(/\r?\n/)) {
  const [name, value] = line.split(" ");
  if (name === "shader") parts.push(Buffer.from(value, "base64").toString("utf8"));
  else meshes[name] = value;
}
const out = path.join(root, "index.html");
const html = `<!doctype html><html lang="fr"><meta charset="UTF-8"><title>AR Pet · inspection graphique</title><style>*{box-sizing:border-box}
body{max-width:1450px;margin:auto;background:#112729;font:16px Segoe UI;color:#f8f6ea;padding:30px 34px}small{color:#8ad9c9;font:600 14px Consolas;letter-spacing:1.6px}h1{font-size:30px;letter-spacing:-.6px;margin:6px 0 22px}
main{display:grid;grid-template-columns:repeat(3,1fr);gap:18px 16px}article{border-radius:8px;overflow:hidden;background:#203a3c}canvas{width:100%;display:block}section{padding:10px 16px 13px}b{font-size:18px;font-weight:600}p{margin:3px 0 0;color:#c4d7d4;font-size:15px}footer{margin-top:17px;font-size:15px;color:#c4d7d4}@media(max-width:900px){main{grid-template-columns:1fr}}</style>
<body>
<small>AR PET &nbsp;/&nbsp; CONTRÔLE DU RENDU</small>
<h1>Pelage, appui et regard du compagnon</h1>
<main>
</main>
<footer>Reconstitution sur PC à partir des maillages Java et des shaders du projet. Caméra virtuelle, luminosité constante. Les poses sont imposées pour comparer les états. La lumière et la tenue du repère physique restent à vérifier sur téléphone.</footer>`;
fs.writeFileSync(
  out,
  html +
    "<script>(" +
    draw.toString() +
    ")(" +
    JSON.stringify({ parts, meshes }) +
    ")</script></body></html>",
);
console.log(pathToFileURL(out).href);
function draw({ parts, meshes }) {
  // Matrices en colonnes, avec vue forcée pour dissocier orientation et placement.
  const mul = (a, b) =>
    a.map((_, i) => [0, 1, 2, 3].reduce((v, k) => v + a[k * 4 + (i % 4)] * b[Math.floor(i / 4) * 4 + k], 0));
  const S = (x, y, z) => [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1];
  const T = (x, y, z) => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1];
  const RX = (t) => [1, 0, 0, 0, 0, Math.cos(t), Math.sin(t), 0, 0, -Math.sin(t), Math.cos(t), 0, 0, 0, 0, 1];
  const RY = (t) => [Math.cos(t), 0, -Math.sin(t), 0, 0, 1, 0, 0, Math.sin(t), 0, Math.cos(t), 0, 0, 0, 0, 1];
  const raw = Object.fromEntries(
    Object.entries(meshes).map(([k, v]) => [
      k,
      new Float32Array(Uint8Array.from(atob(v), (c) => c.charCodeAt(0)).buffer),
    ]),
  );
  const rad = Math.PI / 180;
  // Le profil et le dos sont imposés. Ces angles ne prouvent aucun suivi physique.
  const tests = [
    ["01   Face · Lite", "Léger, 1 520 mèches.", "LOW", 0, 14, 1, 1, 1, 0],
    ["02   Face · niveau par défaut AR", "Détaillé, 3 900 mèches.", "MEDIUM", 0, 14, 1, 1, 1, 0],
    ["03   Face · niveau maximal", "Très détaillé, 7 800 mèches.", "HIGH", 0, 14, 1, 1, 1, 0],
    ["04   Profil · contact au sol", "Léger, regard au ras du sol.", "LOW", 90, 3, 1, 1, 1, 0],
    ["05   Dos · silhouette", "Détaillé, caméra légèrement surélevée.", "MEDIUM", 180, 14, 1, 1, 1, 0],
    [
      "06   Repos profond · trois quarts",
      "Léger, paupières fermées.",
      "LOW",
      38,
      14,
      1 / Math.sqrt(0.61),
      0.61,
      0,
      0,
    ],
    ["07   Mi-course · face", "Détaillé, ouverture à 50 %.", "MEDIUM", 0, 10, 1, 1, 0.5, 0],
    ["08   Profil · paupières closes", "Détaillé, volume des yeux intact.", "MEDIUM", -74, 6, 1, 1, 0, 0],
    [
      "09   Rattrapage · sommet",
      "Léger, pénombre à 16 cm de hauteur.",
      "LOW",
      -19,
      20,
      0.96,
      1.08,
      1,
      0.16,
      1.9,
    ],
    ["10   Lite à deux mètres", "Fond sombre, vue à hauteur de main.", "LOW", -25, 30, 1, 1, 1, 0, 2, 0.22],
    [
      "11   Détaillé à deux mètres",
      "Fond sombre, vue à hauteur de main.",
      "MEDIUM",
      -25,
      30,
      1,
      1,
      1,
      0,
      2,
      0.22,
    ],
    [
      "12   Très détaillé à deux mètres",
      "Fond sombre, vue à hauteur de main.",
      "HIGH",
      -25,
      30,
      1,
      1,
      1,
      0,
      2,
      0.22,
    ],
    ["13   Lite · vue du téléphone", "Face, caméra à 1,25 m du sol.", "LOW", 0, 40.2, 1, 1, 1, 0, 1.57],
    [
      "14   Lite · trois quarts",
      "Le regard suit moins la caméra de côté.",
      "LOW",
      42,
      40.2,
      1,
      1,
      1,
      0,
      1.57,
    ],
    ["15   Lite · en plongée", "Relèvement limité en se rapprochant.", "LOW", 0, 59, 1, 1, 1, 0, 1.42],
  ];
  const surface = document.createElement("canvas");
  surface.width = 820;
  surface.height = 654;
  const gl = surface.getContext("webgl", { preserveDrawingBuffer: true, antialias: true });
  const scene = gl.createTexture();
  gl.bindTexture(gl.TEXTURE_2D, scene);
  gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,1,1,0,gl.RGBA,gl.UNSIGNED_BYTE,new Uint8Array(4));
  gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);
  function program(v, f) {
    let p = gl.createProgram();
    for (const [type, src] of [
      [gl.VERTEX_SHADER, v],
      [gl.FRAGMENT_SHADER, f],
    ]) {
      let s = gl.createShader(type);
      gl.shaderSource(s, src);
      gl.compileShader(s);
      if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(s));
      gl.attachShader(p, s);
    }
    gl.linkProgram(p);
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(p));
    return p;
  }
  if (!gl) throw Error("WebGL requis");
  const pet = program(parts[0], parts[1]),
    shadow = program(parts[2], parts[3]);
  for (const [label, sub, q, yaw, pitch, sx, sy, open, el, dist = 1.45, bg = 0.8] of tests) {
    const box = document.createElement("article");
    box.innerHTML =
      '<canvas width="820" height="654"></canvas><section><b>' + label + "</b><p>" + sub + "</p></section>";
    document.querySelector("main").append(box);
    const focusY = 0.235 + el * 0.55;
    const view = [T(0, 0, -dist), RX(pitch * rad), RY(-yaw * rad), T(0, -focusY, 0)].reduce(mul);
    const proj = [(4.35 * 654) / 820, 0, 0, 0, 0, 4.35, 0, 0, 0, 0, -1.002, -1, 0, 0, -0.07007, 0],
      vp = mul(proj, view);
    const mat = (p, name, m) => gl.uniformMatrix4fv(gl.getUniformLocation(p, name), false, m);
    const val = (p, name, v) => gl.uniform1f(gl.getUniformLocation(p, name), v);
    function bind(p, data, attrs, stride) {
      let b = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, b);
      gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
      for (let [key, n, off] of attrs) {
        let loc = gl.getAttribLocation(p, key);
        gl.vertexAttribPointer(loc, n, gl.FLOAT, false, stride * 4, off * 4);
        gl.enableVertexAttribArray(loc);
      }
    }
    gl.clearColor(bg - 0.01, bg + 0.01, bg + 0.02, 1);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    gl.disable(gl.DEPTH_TEST);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
    gl.useProgram(shadow);
    mat(shadow, "uMvp", [vp, T(0, 0.001, 0), S(0.384 * sx, 1, 0.384 * sx)].reduce(mul));
    val(shadow, "uHeight", el);
    gl.uniform2f(gl.getUniformLocation(shadow, "uContact"), 0.56, 0.4);
    gl.uniform2f(gl.getUniformLocation(shadow, "uDirection"), -0.48, 0.62);
    bind(shadow, new Float32Array([-1, 0, -1, 1, 0, -1, -1, 0, 1, 1, 0, 1]), [["aPos", 3, 0]], 3);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    gl.disable(gl.BLEND);
    gl.enable(gl.DEPTH_TEST);
    gl.useProgram(pet);
    const [ax, ay, az, planted, free] = raw[q + "_body"];
    const t = Math.min(1, el / 0.065);
    const sole = planted + (free - planted) * t * t * (3 - 2 * t);
    const X = 0.24 * sx * ax,
      Y = 0.24 * sy * ay,
      Z = 0.24 * sx * az;
    const body = mul(T(0, el - Y * sole, 0), S(X, Y, Z));
    const normal = S(1 / X, 1 / Y, 1 / Z);
    const camera = [0, 4, 8].map(
      (i) => -view[i] * view[12] - view[i + 1] * view[13] - view[i + 2] * view[14],
    );
    gl.uniform3f(gl.getUniformLocation(pet, "uCamera"), ...camera);
    val(pet, "uLight", 1);
    gl.uniform3f(gl.getUniformLocation(pet, "uKey"), -0.48, 0.76, 0.62);
    gl.uniform3f(gl.getUniformLocation(pet, "uTint"), 1, 1, 1);
    gl.uniform2f(gl.getUniformLocation(pet, "uSway"), 0, 0);
    val(pet, "uOpen", open);
    const horizontal = Math.hypot(camera[0], camera[2]);
    const attention = Math.max(0, Math.cos(yaw * rad)) * Math.min(1, horizontal / 0.25);
    const dy = camera[1] - (body[13] + body[5] * raw.dimensions[1]);
    gl.uniform2f(
      gl.getUniformLocation(pet, "uGaze"),
      0.24 * Math.sin(yaw * rad) * attention,
      (attention * dy) / Math.max(0.25, Math.hypot(dy, horizontal)),
    );
    function part(name, sign, m, n) {
      mat(pet, "uMvp", mul(vp, m));
      mat(pet, "uModel", m);
      mat(pet, "uNormal", n);
      val(pet, "uSole", sign === 0 ? sole : -1);
      val(pet, "uSide", sign);
      bind(
        pet,
        raw[name],
        [
          ["aPos", 3, 0],
          ["aNormal", 3, 3],
          ["aShade", 1, 6],
        ],
        7,
      );
      gl.drawArrays(gl.TRIANGLES, 0, raw[name].length / 7);
    }
    part(q, 0, body, normal);
    const [x, y, z, w, h, d, pan, tilt] = raw.dimensions;
    for (let sign of [-1, 1]) {
      const axes = mul(RY(sign * pan * rad), RX(tilt * rad));
      part(
        "eye",
        sign,
        [body, T(sign * x, y, z), axes, S(w, h, d)].reduce(mul),
        [normal, axes, S(1 / w, 1 / h, 1 / d)].reduce(mul),
      );
    }
    box.querySelector("canvas").getContext("2d").drawImage(surface, 0, 0);
    if (gl.getError() != gl.NO_ERROR) throw Error("GL");
  }
}
