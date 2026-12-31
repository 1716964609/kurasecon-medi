import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // サーバーには、動かすのに要るファイルだけを送る
  output: "standalone",
  cacheComponents: true,
  partialPrefetching: true,
  // 開発用の丸い印は、画面のボタンと間違えるので出さない
  devIndicators: false,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
