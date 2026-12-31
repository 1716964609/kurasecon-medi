// シェーマの下絵。すべて自分で描いた簡単な形で、ほかの教材の図は使っていない。

export const SIZE = 480;

type Stroke = { points: string; width: number };
type Template = { name: string; shapes?: Stroke[]; extra?: string };

const line = (points: string, width: number): Stroke => ({ points, width });

const BODY: Stroke[] = [
  line("240,74 240,76", 66),
  line("240,104 240,140", 28),
  line("212,150 268,150 262,262 218,262 212,150", 40),
  line("240,150 240,262", 50),
  line("202,148 172,226 160,300", 26),
  line("278,148 308,226 320,300", 26),
  line("220,270 212,360 208,444", 36),
  line("260,270 268,360 272,444", 36),
];

const HAND: Stroke[] = [
  line("200,300 280,300 276,372 206,372 200,300", 60),
  line("240,300 240,372", 80),
  line("190,284 176,150", 34),
  line("226,276 222,110", 34),
  line("262,276 270,122", 34),
  line("296,288 318,168", 30),
  line("190,356 126,276", 34),
];

const FOOT: Stroke[] = [
  line("226,220 262,410", 92),
  line("244,240 254,400", 110),
  line("184,170 186,176", 60),
  line("226,140 228,150", 34),
  line("256,146 258,156", 30),
  line("284,160 284,168", 28),
  line("308,182 306,190", 26),
];

export const TEMPLATES: Template[] = [
  { name: "白紙" },
  {
    name: "全身（前）",
    shapes: BODY,
    extra: `<circle cx="229" cy="70" r="2.5"/><circle cx="251" cy="70" r="2.5"/><path d="M230 88q10 7 20 0"/><circle cx="240" cy="232" r="2"/>`,
  },
  { name: "全身（後）", shapes: BODY, extra: `<path d="M240 146v100M212 178q8 14 22 10M268 178q-8 14-22 10"/>` },
  { name: "左手（手のひら）", shapes: HAND, extra: `<path d="M176 330q50-30 118-8M190 372q0-60 50-70"/>` },
  { name: "右足（足の甲）", shapes: FOOT },
];

/** 太い線を黒と白で 2 回重ねると、外側の輪郭だけが残る */
export function templateUrl({ shapes = [], extra = "" }: Template) {
  const draw = (color: string, extraWidth: number) =>
    shapes
      .map((s) => `<polyline points="${s.points}" stroke="${color}" stroke-width="${s.width + extraWidth}"/>`)
      .join("");
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${SIZE}" height="${SIZE}" viewBox="0 0 ${SIZE} ${SIZE}"><rect width="100%" height="100%" fill="#fff"/><g fill="none" stroke-linecap="round" stroke-linejoin="round">${draw("#6b6b76", 5)}${draw("#fff", 0)}<g stroke="#6b6b76" stroke-width="2">${extra}</g></g></svg>`;
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`;
}
