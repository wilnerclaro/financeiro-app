import { tokenDoFragmento } from './token-do-fragmento';

describe('tokenDoFragmento', () => {
  it('lê o código só do fragmento token=', () => {
    expect(tokenDoFragmento('token=abc')).toBe('abc');
    expect(tokenDoFragmento('token=')).toBeNull();
    expect(tokenDoFragmento('outra=abc')).toBeNull();
    expect(tokenDoFragmento(null)).toBeNull();
  });
});
