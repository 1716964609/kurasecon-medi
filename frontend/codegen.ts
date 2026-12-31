import type { CodegenConfig } from "@graphql-codegen/cli";
import { readFileSync } from "node:fs";

/** バックエンドが書き出したスキーマ（./gradlew exportGraphqlSchema） */
const SCHEMA = "../backend/schema.graphql";

const SCALARS: Record<string, string> = { Long: "number", Decimal: "string", Date: "string", DateTime: "string" };

/** 状態や区分は、値を限ったスカラーで届く。説明にある「次のどれか：A、B」から、文字の組の型を作る */
for (const [, values, name] of readFileSync(SCHEMA, "utf8").matchAll(/^"次のどれか：(.+)"\nscalar (\w+)/gm)) {
  SCALARS[name] = values
    .split("、")
    .map((value) => JSON.stringify(value))
    .join(" | ");
}

const config: CodegenConfig = {
  schema: SCHEMA,
  documents: ["src/**/*.{ts,tsx}", "!src/gql/**"],
  generates: {
    "src/gql/": {
      preset: "client",
      presetConfig: { fragmentMasking: false },
      config: {
        documentMode: "string",
        scalars: SCALARS,
        strictScalars: true,
        useTypeImports: true,
        skipTypename: true,
      },
    },
  },
};

export default config;
