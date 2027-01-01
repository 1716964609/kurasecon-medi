import { ApiError } from "./api";

/** 文字を読める大きさを残して、送る量を減らす */
const MAX_LENGTH = 2560;

/** iPhone の写真（HEIC）を JPEG にする。Chrome と、文字を読む AI は、HEIC を開けない。ほかの形式は、そのまま返す */
export async function withoutHeic(file: File): Promise<File> {
  if (!/^image\/hei[cf]/.test(file.type) && !/\.hei[cf]$/i.test(file.name)) return file;

  const jpeg = await toJpeg(file).catch(() => null);
  if (!jpeg) throw new ApiError("INVALID", ["この写真を開けませんでした。JPEG か PNG の写真を選んでください"]);
  return new File([jpeg], file.name.replace(/\.[^.]+$/, ".jpg"), { type: "image/jpeg" });
}

async function toJpeg(file: File): Promise<Blob | null> {
  // 大きいので、使うときだけ読み込む
  const { heicTo } = await import("heic-to/next");
  const photo = await heicTo({ blob: file, type: "bitmap" });
  const scale = Math.min(1, MAX_LENGTH / Math.max(photo.width, photo.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(photo.width * scale);
  canvas.height = Math.round(photo.height * scale);
  canvas.getContext("2d")!.drawImage(photo, 0, 0, canvas.width, canvas.height);
  photo.close();
  return new Promise((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.9));
}
