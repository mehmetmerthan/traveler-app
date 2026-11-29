import { languages } from '@/lib/i18n/languages';

type Catalog = {
  settings: {
    privacy: {
      private: Record<string, string>;
      public: Record<string, string>;
      publicDialogBody: string;
    };
  };
  safety: {
    block: { effects: Record<string, string> } & Record<string, unknown>;
    blocked: Record<string, string>;
    report: Record<string, unknown>;
  };
};

const catalogs = (['tr', 'en'] as const).map(
  (language) => [language, languages[language].translation as unknown as Catalog] as const,
);

describe.each(catalogs)('safety and privacy copy (%s)', (_language, catalog) => {
  it('explains what a private account means and what going public does (BR-12.6, BR-12.7)', () => {
    const { private: priv, publicDialogBody } = catalog.settings.privacy;
    for (const key of ['requests', 'content', 'basics', 'followers', 'goingPublic']) {
      expect(priv[key]?.length).toBeGreaterThan(0);
    }
    expect(publicDialogBody.length).toBeGreaterThan(0);
  });

  it('states every effect of blocking and the unblock rules', () => {
    for (const key of ['hidden', 'follows', 'content', 'unblock']) {
      expect(catalog.safety.block.effects[key]?.length).toBeGreaterThan(0);
    }
    for (const key of ['dialogTitle', 'dialogBody', 'unblocked', 'gone', 'unblockLabel']) {
      expect(catalog.safety.blocked[key]?.length).toBeGreaterThan(0);
    }
  });

  it('words the already-reported answer as its own success', () => {
    const report = catalog.safety.report as Record<string, string>;
    expect(report.alreadyTitle).not.toBe(report.successTitle);
    expect(report.alreadyTitle.length).toBeGreaterThan(0);
  });
});
