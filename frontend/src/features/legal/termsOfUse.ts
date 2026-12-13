import type { Locale } from '../../i18n/locales'
import { YOUTUBE_TERMS_URL, type LegalDocument } from './legalDocument'

/** Must equal `app.legal.terms-version` of the backend (application.yml). */
export const TERMS_VERSION = '2026-12-13'

/**
 * The Terms of Use, one document per language. A DRAFT for the operator's review: it states the product
 * rules the application enforces today and lists in `pending` the legal clauses the operator still has to
 * decide or have reviewed. No operator details, liability terms or governing law are invented.
 */
export const TERMS_OF_USE: Readonly<Record<Locale, LegalDocument>> = {
  en: {
    version: TERMS_VERSION,
    updated: 'Version 2026-12-13 (draft)',
    intro:
      'These Terms of Use apply to Online Casino Simulator. By creating an account, or by accepting them when asked, you agree to them.',
    pending: [
      "The operator's identity and contact details",
      'Liability, warranties and availability of the service',
      'Governing law and dispute resolution',
      "The operator's rules for disabling or closing accounts",
      'Legal review of the whole document',
    ],
    sections: [
      {
        heading: 'What the application is',
        paragraphs: [
          'Online Casino Simulator is an educational and entertainment casino simulator. It shows how casino games, odds and probabilities work. It does not provide real-money gambling.',
        ],
      },
      {
        heading: 'Age',
        paragraphs: ['You must be at least 18 years old to create and use an account. You confirm this when you register.'],
      },
      {
        heading: 'Virtual coins',
        items: [
          'Virtual coins have no monetary value.',
          'There are no real-money deposits, withdrawals, purchases or redeemable prizes.',
          'Coins cannot be bought, sold, exchanged or paid out, and they cannot be transferred to other players.',
        ],
      },
      {
        heading: 'Your account',
        items: [
          'Use your own email address and keep your password secret; you are responsible for what is done with your account.',
          'You can correct your display name and interests and delete your account in your profile at any time.',
        ],
      },
      {
        heading: 'Acceptable use',
        items: [
          'Do not attack, overload or try to gain unauthorised access to the application or other accounts.',
          'Do not use automated means to play, register or sign in, or to get around the limits of the application.',
          'An account that breaks these terms may be disabled.',
        ],
      },
      {
        heading: 'Embedded YouTube videos',
        paragraphs: [
          'The Academy can show optional videos from YouTube. Watching them is never required and never earns coins. If you play a video, the YouTube Terms of Service also apply to you.',
        ],
        links: [{ label: 'YouTube Terms of Service', href: YOUTUBE_TERMS_URL }],
      },
      {
        heading: 'Responsible play',
        paragraphs: [
          'The simulator is not a treatment for gambling problems. If gambling is causing you harm, please contact a professional support service.',
        ],
      },
      {
        heading: 'Changes',
        paragraphs: [
          'When these terms or the Privacy Policy change, you will be asked to accept the new version before you continue to use the player features.',
        ],
      },
    ],
  },
  bg: {
    version: TERMS_VERSION,
    updated: 'Версия 2026-12-13 (проект)',
    intro:
      'Тези Общи условия се прилагат за Online Casino Simulator. Като създадете профил или ги приемете, когато бъдете помолени, вие се съгласявате с тях.',
    pending: [
      'Самоличността и данните за контакт на оператора',
      'Отговорност, гаранции и наличност на услугата',
      'Приложимо право и решаване на спорове',
      'Правилата на оператора за спиране или закриване на профили',
      'Правен преглед на целия документ',
    ],
    sections: [
      {
        heading: 'Какво представлява приложението',
        paragraphs: [
          'Online Casino Simulator е образователен и развлекателен симулатор на казино. Той показва как работят казино игрите, шансовете и вероятностите. Приложението не предлага хазарт с реални пари.',
        ],
      },
      {
        heading: 'Възраст',
        paragraphs: ['Трябва да сте навършили 18 години, за да създадете и ползвате профил. Потвърждавате това при регистрация.'],
      },
      {
        heading: 'Виртуални монети',
        items: [
          'Виртуалните монети нямат парична стойност.',
          'Няма депозити, тегления, покупки или награди с реални пари.',
          'Монетите не могат да се купуват, продават, обменят или изплащат и не могат да се прехвърлят на други играчи.',
        ],
      },
      {
        heading: 'Вашият профил',
        items: [
          'Използвайте собствен имейл адрес и пазете паролата си в тайна; вие отговаряте за действията с профила си.',
          'Можете по всяко време да коригирате показваното си име и интересите си и да изтриете профила си от страницата на профила.',
        ],
      },
      {
        heading: 'Допустимо ползване',
        items: [
          'Не атакувайте, не претоварвайте приложението и не опитвайте неразрешен достъп до него или до чужди профили.',
          'Не използвайте автоматизирани средства за игра, регистрация или вход или за заобикаляне на ограниченията на приложението.',
          'Профил, който нарушава тези условия, може да бъде спрян.',
        ],
      },
      {
        heading: 'Вградени видеа от YouTube',
        paragraphs: [
          'Академията може да показва видеа от YouTube по желание. Гледането им никога не е задължително и никога не носи монети. Ако пуснете видео, за вас се прилагат и Общите условия на YouTube.',
        ],
        links: [{ label: 'Общи условия на YouTube', href: YOUTUBE_TERMS_URL }],
      },
      {
        heading: 'Отговорна игра',
        paragraphs: [
          'Симулаторът не е лечение на проблеми с хазарта. Ако хазартът ви вреди, моля, потърсете професионална помощ.',
        ],
      },
      {
        heading: 'Промени',
        paragraphs: [
          'Когато тези условия или Политиката за поверителност се променят, ще бъдете помолени да приемете новата версия, преди да продължите да ползвате функциите за играчи.',
        ],
      },
    ],
  },
}
