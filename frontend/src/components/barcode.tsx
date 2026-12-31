/** CODE128 の、0 から 105 の値の線の太さ。黒、白の順に六つずつ */
const PATTERNS = (
  "212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 112232 122132 122231 113222 " +
  "123122 123221 223211 221132 221231 213212 223112 312131 311222 321122 321221 312212 322112 322211 212123 212321 " +
  "232121 111323 131123 131321 112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121 " +
  "313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111 314111 221411 431111 111224 " +
  "111422 121124 121421 141122 141221 112214 112412 122114 122411 142112 142211 241211 221114 413111 241112 134111 " +
  "111242 121142 121241 114212 124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 " +
  "114311 411113 411311 113141 114131 311141 411131 211412 211214 211232"
).split(" ");
const START_B = 104;
const STOP = "2331112";

/** 印刷できる英数字と記号を、CODE128 のコード B で表す。バーコードリーダーと電話のカメラで読める */
function encode(value: string) {
  const codes = [...value].map((char) => char.charCodeAt(0) - 32);
  const checksum = codes.reduce((sum, code, index) => sum + code * (index + 1), START_B) % 103;
  return [START_B, ...codes, checksum].map((code) => PATTERNS[code]).join("") + STOP;
}

export function Barcode({ value }: { value: string }) {
  const widths = [...encode(value)].map(Number);
  const starts = widths.map((_, index) => widths.slice(0, index).reduce((sum, width) => sum + width, 0));
  const total = widths.reduce((sum, width) => sum + width, 0);

  return (
    <div className="flex flex-col items-center gap-0.5">
      <svg
        viewBox={`0 0 ${total} 24`}
        preserveAspectRatio="none"
        shapeRendering="crispEdges"
        // 細い線が画面の点の途中に来ると読めないので、いちばん細い線を 2 px にそろえる
        width={total * 2}
        className="h-12"
        role="img"
        aria-label={value}
      >
        {widths.map((width, index) =>
          index % 2 === 0 ? <rect key={index} x={starts[index]} y={0} width={width} height={24} fill="black" /> : null,
        )}
      </svg>
      <span className="text-xs">{value}</span>
    </div>
  );
}
