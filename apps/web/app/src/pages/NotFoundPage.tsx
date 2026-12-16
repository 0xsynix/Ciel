import { PageHeader } from '@/components/PageHeader';
import { PrefetchLink } from '@/components/PrefetchLink';

export default function NotFoundPage() {
  return (
    <>
      <PageHeader title="No such page" />
      <p className="mx-(--body-gutter) my-2 type-title-3 text-secondary">
        There’s no page here. <PrefetchLink to="/home" className="text-key hover:underline">Go to Home</PrefetchLink>
      </p>
    </>
  );
}
