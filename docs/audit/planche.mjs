// Planche d'inspection du rendu de 6442529. Depuis la racine du dépôt, avec Node et JDK 17.
// Seuls des fichiers temporaires sont produits. Aucune dépendance npm ou Android.
import fs from "node:fs";
import path from "node:path";
import os from "node:os";
import { execFileSync } from "node:child_process";
import { pathToFileURL } from "node:url";

const root = fs.mkdtempSync(path.join(os.tmpdir(), "arpet-planche-"));
const render = "app/src/main/java/fr/arpet/app/render/";
const read = (name) => fs.readFileSync(render + name + ".java", "utf8");
const parts = [...read("PetRenderer").matchAll(/"((?:attribute|precision)[^"]+)"/g)].map((m) => m[1]);
const mesh = read("Mesh");
const sphere = mesh
  .slice(mesh.indexOf("static Mesh sphere("), mesh.indexOf("void draw("))
  .replace("static Mesh sphere", "static float[] sphere")
  .replace("return new Mesh(a);", "return a;");
if (parts.length !== 4 || !sphere.includes("return a;"))
  throw Error("Le moteur de rendu a changé, vérifier le protocole de 6442529.");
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
    for(var q:FurQuality.values())dump(q.name(),FurGeometry.generate(q));
    dump("eye",sphere(12,18));
  }
  ${sphere}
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
]);
const data = execFileSync("java", ["-cp", root, "fr.arpet.app.render.Export"], {
  encoding: "utf8",
  maxBuffer: 16 * 1024 * 1024,
});
const meshes = Object.fromEntries(
  data
    .trim()
    .split(/\r?\n/)
    .map((line) => line.split(" ")),
);
const out = path.join(root, "index.html");
const html = `<!doctype html><html lang="fr"><meta charset="UTF-8"><title>AR Pet · inspection de 6442529</title><style>*{box-sizing:border-box}
body{max-width:1450px;margin:auto;background:#112729;font:16px Segoe UI;color:#f8f6ea;padding:30px 34px}small{color:#8ad9c9;font:600 14px Consolas;letter-spacing:1.6px}h1{font-size:30px;letter-spacing:-.6px;margin:6px 0 22px}
main{display:grid;grid-template-columns:repeat(3,1fr);gap:18px 16px}article{border-radius:8px;overflow:hidden;background:#203a3c}canvas{width:100%;display:block}section{padding:10px 16px 13px}b{font-size:18px;font-weight:600}p{margin:3px 0 0;color:#c4d7d4;font-size:15px}footer{margin-top:17px;font-size:15px;color:#c4d7d4}@media(max-width:900px){main{grid-template-columns:1fr}}</style>
<body>
<small>AR PET &nbsp;/&nbsp; 6442529 &nbsp;·&nbsp; 12 DÉCEMBRE 2026</small>
<h1>Pelage, appui et regard du compagnon</h1>
<main>
</main>
<footer>Reconstitution sur PC à partir des maillages Java et des shaders du projet. Caméra virtuelle, fond neutre et lumière à 1. Les angles sont imposés pour l’inspection.</footer>`;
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
    a.map((_, i) =>
      [0, 1, 2, 3].reduce((v, k) => v + a[k * 4 + (i % 4)] * b[Math.floor(i / 4) * 4 + k], 0),
    );
  const S = (x, y, z) => [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1];
  const T = (x, y, z) => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1];
  const RX = (t) => [
    1,
    0,
    0,
    0,
    0,
    Math.cos(t),
    Math.sin(t),
    0,
    0,
    -Math.sin(t),
    Math.cos(t),
    0,
    0,
    0,
    0,
    1,
  ];
  const RY = (t) => [
    Math.cos(t),
    0,
    -Math.sin(t),
    0,
    0,
    1,
    0,
    0,
    Math.sin(t),
    0,
    Math.cos(t),
    0,
    0,
    0,
    0,
    1,
  ];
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
      "Léger, ouverture des yeux à 15 %.",
      "LOW",
      38,
      14,
      1 / Math.sqrt(0.61),
      0.61,
      0.15,
      0,
    ],
  ];
  for (const [label, sub, q, yaw, pitch, sx, sy, open, el] of tests) {
    const box = document.createElement("article");
    box.innerHTML =
      '<canvas width="820" height="654"></canvas><section><b>' + label + "</b><p>" + sub + "</p></section>";
    document.querySelector("main").append(box);
    const gl = box
      .querySelector("canvas")
      .getContext("webgl", { preserveDrawingBuffer: true, antialias: true });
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
    const view = [T(0, 0, -1.45), RX(pitch * rad), RY(-yaw * rad), T(0, -0.222, 0)].reduce(mul);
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
    gl.clearColor(0.79, 0.81, 0.82, 1);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
    gl.useProgram(shadow);
    mat(shadow, "uMvp", [vp, T(0, 0.003, 0), S(0.36 * sx, 1, 0.36 * sx)].reduce(mul));
    val(shadow, "uAlpha", 0.37 / (1 + el * 4));
    bind(shadow, new Float32Array([-1, 0, -1, 1, 0, -1, -1, 0, 1, 1, 0, 1]), [["aPos", 3, 0]], 3);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    gl.disable(gl.BLEND);
    gl.enable(gl.DEPTH_TEST);
    gl.useProgram(pet);
    function part(name, x, y, z, a, b, c, r, g, blue, shine) {
      let m = [
        T(0, 0.003 + 0.24 * sy + el, 0),
        S(0.24 * sx, 0.24 * sy, 0.24 * sx),
        T(x, y, z),
        S(a, b, c),
      ].reduce(mul);
      mat(pet, "uMvp", mul(vp, m));
      mat(pet, "uModel", S(1 / m[0], 1 / m[5], 1 / m[10]));
      val(pet, "uLight", 1);
      val(pet, "uGloss", shine);
      val(pet, "uCoat", name === "eye" ? 0 : 1);
      gl.uniform3f(gl.getUniformLocation(pet, "uColor"), r, g, blue);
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
    part(q, 0, 0, 0, 1, 1, 1, 0.087, 0.083, 0.085, 0.021);
    for (let x of [-0.34, 0.34]) {
      part("eye", x, 0.14, 0.83, 0.265, 0.3 * open, 0.225, 0.94, 0.87, 0.73, 0.13);
      part("eye", x, 0.14, 1.023, 0.137, 0.169 * open, 0.065, 0.18, 0.095, 0.052, 0.1);
      part("eye", x, 0.14, 1.081, 0.082, 0.107 * open, 0.035, 0.023, 0.021, 0.02, 0.22);
      if (open > 0.4) part("eye", x - 0.03, 0.2, 1.109, 0.029, 0.029, 0.012, 1, 1, 1, 0);
    }
    if (gl.getError() != gl.NO_ERROR) throw Error("GL");
  }
}
