import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { Button } from './Button';

describe('Button', () => {
  it('renders an accessible primary button by default', () => {
    render(<Button>Create shipment</Button>);

    const button = screen.getByRole('button', { name: 'Create shipment' });

    expect(button).toHaveAttribute('type', 'button');
    expect(button).toHaveAttribute('aria-busy', 'false');
    expect(button).toHaveClass('bg-wj-steel');
    expect(button).toBeEnabled();
  });

  it('invokes its supplied action', () => {
    const action = vi.fn();

    render(<Button onClick={action}>Continue</Button>);

    fireEvent.click(screen.getByRole('button'));

    expect(action).toHaveBeenCalledTimes(1);
  });

  it('blocks interactions when disabled', () => {
    const action = vi.fn();

    render(
      <Button disabled onClick={action}>
        Continue
      </Button>,
    );

    const button = screen.getByRole('button');

    expect(button).toBeDisabled();

    fireEvent.click(button);

    expect(action).not.toHaveBeenCalled();
  });

  it('prevents duplicate interaction while loading', () => {
    const action = vi.fn();

    render(
      <Button loading onClick={action}>
        Saving shipment
      </Button>,
    );

    const button = screen.getByRole('button', { name: 'Saving shipment' });

    expect(button).toBeDisabled();
    expect(button).toHaveAttribute('aria-busy', 'true');

    fireEvent.click(button);

    expect(action).not.toHaveBeenCalled();
  });

  it.each([
    ['primary', 'bg-wj-steel'],
    ['secondary', 'bg-wj-surface'],
    ['ghost', 'bg-transparent'],
    ['danger', 'border-wj-critical'],
  ] as const)('applies the %s variant', (variant, expectedClass) => {
    render(<Button variant={variant}>Action</Button>);

    expect(screen.getByRole('button')).toHaveClass(expectedClass);
  });

  it('preserves explicit form and accessibility attributes', () => {
    render(
      <Button type="submit" className="w-full" aria-label="Submit shipment">
        Submit
      </Button>,
    );

    const button = screen.getByRole('button', { name: 'Submit shipment' });

    expect(button).toHaveAttribute('type', 'submit');
    expect(button).toHaveClass('w-full');
  });
});
