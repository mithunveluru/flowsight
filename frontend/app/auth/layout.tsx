import { AuthSide } from "@/components/landing/auth-side";

export default function AuthLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="min-h-screen w-full lg:grid lg:grid-cols-2">
      <AuthSide />
      <main className="flex items-start justify-center px-4 py-sp-max sm:px-6 sm:py-sp-hero lg:min-h-screen lg:items-center lg:px-12">
        <div className="glass w-full max-w-md rounded-lg p-6 sm:p-10">{children}</div>
      </main>
    </div>
  );
}
