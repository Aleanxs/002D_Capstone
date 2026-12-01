import { Dashboard } from '@/components/dashboard';
export default async function Page({
  params,
}: {
  params: Promise<{ role: string; section?: string[] }>;
}) {
  const { section } = await params;
  return <Dashboard section={section?.[0] ?? 'inicio'} />;
}
