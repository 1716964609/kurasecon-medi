"use client";

import { useEffect, useEffectEvent, useRef, useState } from "react";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

/** 画像を調べる間隔。短すぎると、端末が熱くなる */
const INTERVAL_MS = 200;
/** 同じものを続けて読んだときに、次に受け取るまでの時間 */
const REPEAT_MS = 2_500;

/** カメラでバーコードを読む。カメラを使えないときは、番号を手で入れる。映した画像は、端末の外に送らない */
export function BarcodeCamera({
  label,
  paused,
  onRead,
  onReadSample,
}: {
  /** 読み取るもの。例：リストバンドを読み取る */
  label: string;
  /** 確かめている間は、次を読まない */
  paused?: boolean;
  onRead: (code: string) => void;
  /** 渡すと、印刷したラベルがなくても試せるボタンを出す */
  onReadSample?: () => void;
}) {
  const video = useRef<HTMLVideoElement>(null);
  const [isBlocked, setIsBlocked] = useState(false);
  const [isTyping, setIsTyping] = useState(false);
  const [typed, setTyped] = useState("");
  const lastRead = useRef({ code: "", at: 0 });

  const onFound = useEffectEvent((code: string) => {
    const now = Date.now();
    if (paused || (lastRead.current.code === code && now - lastRead.current.at < REPEAT_MS)) return;
    lastRead.current = { code, at: now };
    navigator.vibrate?.(60);
    onRead(code);
  });

  useEffect(() => {
    let isOver = false;
    let stream: MediaStream | undefined;
    let timer: ReturnType<typeof setTimeout>;
    const canvas = document.createElement("canvas");
    const context = canvas.getContext("2d", { willReadFrequently: true })!;

    async function start() {
      const [{ readBarcode }, opened] = await Promise.all([
        import("@/lib/read-barcode"),
        navigator.mediaDevices.getUserMedia({
          video: { facingMode: { ideal: "environment" }, width: { ideal: 1280 }, height: { ideal: 720 } },
        }),
      ]);
      stream = opened;
      const element = video.current;
      if (isOver || !element) return stop();
      element.srcObject = stream;
      await element.play();

      async function look() {
        if (isOver || !element) return;
        if (element.videoWidth > 0) {
          canvas.width = element.videoWidth;
          canvas.height = element.videoHeight;
          context.drawImage(element, 0, 0);
          const code = await readBarcode(context.getImageData(0, 0, canvas.width, canvas.height));
          if (code && !isOver) onFound(code);
        }
        timer = setTimeout(look, INTERVAL_MS);
      }
      await look();
    }
    const stop = () => stream?.getTracks().forEach((track) => track.stop());

    start().catch(() => !isOver && setIsBlocked(true));
    return () => {
      isOver = true;
      clearTimeout(timer);
      stop();
    };
  }, []);

  return (
    <div className="flex flex-col gap-2.5">
      {isBlocked ? (
        <Notice tone="pending" title="カメラを使えません">
          ブラウザの設定で、このサイトのカメラを許してください。下のボタンから、番号を入れることもできます。
        </Notice>
      ) : (
        <div className="relative h-52 overflow-hidden rounded-xl bg-stone">
          <video ref={video} playsInline muted aria-label="カメラの映像" className="size-full object-cover" />
          <div aria-hidden className="absolute inset-x-8 inset-y-11 rounded-lg border-2 border-white/90" />
          <p className="absolute inset-x-0 bottom-2.5 text-center font-bold text-white [text-shadow:0_1px_4px_rgb(0_0_0/0.8)]">
            {label}
          </p>
        </div>
      )}
      {isTyping ? (
        <form
          className="flex gap-2"
          onSubmit={(event) => {
            event.preventDefault();
            if (typed.trim()) onRead(typed.trim());
            setTyped("");
          }}
        >
          <Input
            aria-label={label}
            placeholder="バーコードの下の番号"
            autoComplete="off"
            autoCapitalize="characters"
            autoFocus
            className="h-11 bg-background"
            value={typed}
            onChange={(event) => setTyped(event.target.value)}
          />
          <Button type="submit" className="h-11" disabled={!typed.trim() || paused}>
            確かめる
          </Button>
        </form>
      ) : (
        <div className="flex gap-2">
          <Button variant="secondary" className="h-11 flex-1 px-2" onClick={() => setIsTyping(true)}>
            番号を入れる
          </Button>
          {onReadSample && (
            <Button variant="secondary" className="h-11 flex-1 px-2" disabled={paused} onClick={onReadSample}>
              カメラの代わりに読む
            </Button>
          )}
        </div>
      )}
    </div>
  );
}
