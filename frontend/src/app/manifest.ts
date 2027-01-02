import type { MetadataRoute } from "next";
import { PRODUCT_NAME } from "@/lib/product";

/** ホーム画面に追加すると、ブラウザの枠なしで開く */
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: PRODUCT_NAME,
    short_name: "くらせこん",
    start_url: "/home",
    display: "standalone",
    background_color: "#f1ebf8",
    theme_color: "#3a2264",
    icons: [
      { src: "/icon-192.png", sizes: "192x192", type: "image/png" },
      { src: "/icon-512.png", sizes: "512x512", type: "image/png" },
    ],
  };
}
