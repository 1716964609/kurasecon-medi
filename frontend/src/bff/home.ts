import "server-only";
import { redirect } from "next/navigation";
import { graphql } from "@/gql";
import type { HomeQuery } from "@/gql/graphql";
import { callAsStaff, isUnauthenticated } from "./backend";

const HOME = graphql(`
  query Home {
    home {
      staff {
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

/** ログイン中の本人と、選んだ医療機関。つながらないときは null */
export async function readHome(): Promise<Home | null> {
  // ページを作っている間は cookie を書けない。更新したトークンは、続く画面の読み込みで書く
  const { result } = await callAsStaff<HomeQuery>({ query: HOME.toString() });
  if (isUnauthenticated(result)) redirect("/login?expired=1");
  return result.data?.home ?? null;
}
