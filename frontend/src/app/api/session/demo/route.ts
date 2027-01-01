import { demoStaffOf } from "@/bff/demo-staff";
import { openSession } from "@/bff/login";
import { refuseCrossSite, respond } from "@/bff/respond";
import { currentOtp } from "@/bff/totp";
import { giveVisitorId } from "@/bff/visitor";

/** S01 の「パスワードなしで試す」。準備した職員で、ふつうのログインと同じ確認（パスワードとワンタイムパスワード）を受ける */
export async function POST(request: Request) {
  const refused = refuseCrossSite(request);
  if (refused) return refused;

  const { occupation } = await request.json();
  const staff = await demoStaffOf(occupation);
  if (!staff) {
    return respond({ errors: [{ message: "この職種では試せません", extensions: { code: "NOT_FOUND" } }] });
  }
  const session = await openSession({ email: staff.email, password: staff.password, otp: currentOtp(staff.otpKey) });
  if (!("accessToken" in session)) return respond(session);
  // すぐに画面を見られるように、初めの医療機関を選ぶ。左下から選び直せる
  return giveVisitorId(respond({ data: {} }, { ...session, institutionId: session.institutions[0].id }));
}
