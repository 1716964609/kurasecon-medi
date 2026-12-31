import type { Metadata } from "next";
import "@fontsource-variable/noto-sans-jp";
import "@fontsource/shippori-mincho/600.css";
import "./globals.css";
import { Providers } from "@/components/providers";
import { FakeStoreProvider } from "@/fake/store";

export const metadata: Metadata = {
  title: { default: "Henry-PoC", template: "%s｜Henry-PoC" },
  description: "病院向け電子カルテ・オーダー・レセコンの個人 POC。患者はすべて架空です。",
  icons: { icon: "/logo-small.svg" },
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
