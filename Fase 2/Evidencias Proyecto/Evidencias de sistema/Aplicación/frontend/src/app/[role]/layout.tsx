import { notFound } from 'next/navigation';
import { WorkspaceProvider } from '@/components/workspace';

// The provider lives in the layout so it stays mounted while moving between
// sections: the workspace is fetched once instead of on every click, and
// open dialogs aren't wiped by a remount mid-navigation.
export default async function RoleLayout({
  children,
  params,
}: {
  children: React.ReactNode;
  params: Promise<{ role: string }>;
}) {
  const { role } = await params;
  if (!['admin', 'furgonista', 'apoderado', 'colegio'].includes(role)) notFound();
  return <WorkspaceProvider rolePath={role}>{children}</WorkspaceProvider>;
}
