import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { App } from '@/App';

describe('App', () => {
  it('boots the browser router into the app shell on the Kanban home screen', async () => {
    render(<App />);

    expect(await screen.findByRole('heading', { level: 1, name: 'Kanban' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/kanban');
    expect(screen.getByRole('main')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main' })).toBeInTheDocument();
  });
});
