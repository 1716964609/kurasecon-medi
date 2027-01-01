import "server-only";
import { randomUUID } from "node:crypto";
import { cookies } from "next/headers";
import type { NextResponse } from "next/server";
import { COOKIE_OPTIONS } from "./session";

const VISITOR_COOKIE = "kurasecon-visitor";

/** 1 日で消える。AI の回数を数えるほかには使わない */
const MAX_AGE_SECONDS = 24 * 60 * 60;

/** AI の回数を一人ずつ数えるための番号。見本の職員は共用なので、ブラウザごとに、ログインのときに付ける */
export async function giveVisitorId(response: NextResponse) {
  if (!(await readVisitorId())) {
    response.cookies.set(VISITOR_COOKIE, randomUUID(), { ...COOKIE_OPTIONS, maxAge: MAX_AGE_SECONDS });
  }
  return response;
}

export const readVisitorId = async () => (await cookies()).get(VISITOR_COOKIE)?.value;
