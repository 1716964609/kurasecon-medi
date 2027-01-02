import { prepareZXingModule, readBarcodes } from "zxing-wasm/reader";

// 読み取りの部品は、初めてカメラを開いたときにだけ届ける。外のサイトからは取らない
const wasm = new URL("zxing-wasm/reader/zxing_reader.wasm", import.meta.url).href;
prepareZXingModule({ overrides: { locateFile: (path: string) => (path.endsWith(".wasm") ? wasm : path) } });

/** 画像の中の、リストバンドか注射ラベルのバーコード（CODE128）。なければ空 */
export async function readBarcode(image: ImageData): Promise<string | undefined> {
  const [found] = await readBarcodes(image, { formats: ["Code128"], maxNumberOfSymbols: 1 });
  return found?.isValid ? found.text : undefined;
}
