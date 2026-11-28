import { foldForSearch, matchesSearch } from './fold';

describe('foldForSearch', () => {
  it('treats the dotted and dotless i like i', () => {
    expect(foldForSearch('İSTANBUL')).toBe('istanbul');
    expect(foldForSearch('ISPARTA')).toBe('isparta');
    expect(foldForSearch('ısparta')).toBe('isparta');
    expect(foldForSearch('Iğdır')).toBe('igdir');
  });

  it('removes Turkish letter marks and accents', () => {
    expect(foldForSearch('Şanlıurfa')).toBe('sanliurfa');
    expect(foldForSearch('Çanakkale Muğla Gümüşhane Ödemiş')).toBe(
      'canakkale mugla gumushane odemis',
    );
    expect(foldForSearch('Hâkkari')).toBe('hakkari');
  });
});

describe('matchesSearch', () => {
  it('matches with or without Turkish characters, in any case', () => {
    expect(matchesSearch('Şanlıurfa', 'sanli')).toBe(true);
    expect(matchesSearch('Şanlıurfa', 'ŞANLI')).toBe(true);
    expect(matchesSearch('Iğdır', 'ığ')).toBe(true);
    expect(matchesSearch('Iğdır', 'igd')).toBe(true);
    expect(matchesSearch('İzmir', 'IZM')).toBe(true);
    expect(matchesSearch('Ankara', 'izm')).toBe(false);
  });

  it('matches everything for an empty query', () => {
    expect(matchesSearch('Ankara', '  ')).toBe(true);
  });
});
