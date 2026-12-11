import { Link } from 'react-router-dom';
import { Empty, Panel } from '../components/ui';

export function NotFoundPage() {
  return (
    <Panel>
      <Empty title="This page does not exist" action={<Link className="btn" to="/">Go to the overview</Link>}>
        The link may be out of date, or the record belongs to another organisation.
      </Empty>
    </Panel>
  );
}
