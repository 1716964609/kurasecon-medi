import "server-only";
import { redirect } from "next/navigation";
import { cache } from "react";
import { graphql } from "@/gql";
import type { HomeQuery } from "@/gql/graphql";
import { callAsStaff, isUnauthenticated } from "./backend";

const HOME = graphql(`
  query Home {
    home {
      staff {
        id
        name
        role
        occupation
      }
      medicalInstitution {
        name
      }
    }
  }
`);

export type Home = HomeQuery["home"];

/** ログイン中の本人を、バックエンドに確かめる */
export const askHome = () => callAsStaff<HomeQuery>({ query: HOME.toString() });

/** ログイン中の本人と、選んだ医療機関。つながらないときは null。1 回の表示では、何度呼んでも一度だけ聞く */
export const readHome = cache(async (): Promise<Home | null> => {
  // ページを作っている間は cookie を書けない。更新したトークンは、続く画面の読み込みで書く
  const { result } = await askHome();
  if (isUnauthenticated(result)) redirect("/login?expired=1");
  return result.data?.home ?? null;
});
