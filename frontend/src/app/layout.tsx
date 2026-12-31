import type { Metadata } from "next";
import "@fontsource-variable/noto-sans-jp";
import "@fontsource/shippori-mincho/600.css";
import "./globals.css";
import { Providers } from "@/components/providers";
import { FakeStoreProvider } from "@/fake/store";
import { PRODUCT_NAME } from "@/lib/product";

export const metadata: Metadata = {
  title: { default: PRODUCT_NAME, template: `%s｜${PRODUCT_NAME}` },
  description: "病院向け電子カルテ・オーダー・レセコンの個人 POC。患者はすべて架空です。",
  icons: { icon: "/logo-small.svg" },
  // 架空の患者の画面なので、検索の結果に出さない
  robots: { index: false, follow: false },
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ja">
      <body>
        <Providers>
          <FakeStoreProvider>{children}</FakeStoreProvider>
        </Providers>
      </body>
    </html>
  );
}
