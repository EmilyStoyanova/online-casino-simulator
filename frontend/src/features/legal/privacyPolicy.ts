import type { Locale } from '../../i18n/locales'
import { GOOGLE_PRIVACY_POLICY_URL, YOUTUBE_TERMS_URL, type LegalDocument } from './legalDocument'

export { GOOGLE_PRIVACY_POLICY_URL, YOUTUBE_TERMS_URL } from './legalDocument'

/** Must equal `app.legal.privacy-version` of the backend (application.yml). */
export const PRIVACY_VERSION = '2026-12-29'

/**
 * The Privacy Policy, one document per language (the `Record` makes both required). A DRAFT for the
 * operator's review: it states only what the application does today (checked against the code,
 * 2026-12-29) and lists in `pending` what the operator still has to decide or provide. Nothing in it is
 * invented: no operator details, legal grounds, retention periods or transfer arrangements.
 */
export const PRIVACY_POLICY: Readonly<Record<Locale, LegalDocument>> = {
  en: {
    version: PRIVACY_VERSION,
    updated: 'Version 2026-12-29 (draft)',
    intro:
      'Online Casino Simulator is an educational and entertainment casino simulator for adults aged 18 and over. It uses virtual coins with no monetary value: there are no real-money deposits, withdrawals or redeemable prizes, and it does not provide real-money gambling. This page describes which data the application processes, why, and which service providers are involved.',
    pending: [
      "The operator's identity and contact details",
      'The legal grounds for each processing purpose',
      'How long account, wallet, game and quiz data, backups and provider records are kept',
      'How to exercise the rights that are not available in the profile (for example access and portability)',
      'Transfers of data outside the EU by the service providers and their safeguards',
      'How long Brevo keeps the sent emails and whether they are deleted after sending (decision D1)',
    ],
    sections: [
      {
        heading: 'Who is responsible',
        paragraphs: [
          "The operator's name and contact details will be published on this page before public registration opens. Public registration is currently closed.",
        ],
      },
      {
        heading: 'Account and email confirmation',
        items: [
          'Your email address, display name and confirmation that you are 18 or older (with its time).',
          'Your password, stored only as a one-way hash, never in readable form.',
          'Your role, account status, and the times of registration, last sign-in and email confirmation.',
          'The interests you choose in your profile (optional).',
          'Your display preferences: reduced motion and sound effects (optional; the device setting and silence apply until you change them).',
          'Which version of the Terms of Use you accepted and of this Privacy Policy you acknowledged, and when.',
        ],
        paragraphs: [
          'Registration and confirmation links are sent by email through Brevo. The links are stored only as hashes and are deleted automatically 7 days after they expire. The technical record of an email, including the address, is deleted 1 day after sending, or 7 days after a failed attempt.',
          'The emails contain no images or tracking pixels and show their links as plain text, not as hyperlinks that a provider could redirect. Brevo receives your address and the content of the email and keeps a copy of sent emails under its own terms.',
        ],
      },
      {
        heading: 'Sign-in, security, cookies and browser storage',
        items: [
          'Session cookie (SESSION; on the public site __Host-SESSION): keeps you signed in. It cannot be read by scripts. A session ends after 30 minutes without activity and at the latest after 12 hours; it is stored in the database.',
          'XSRF-TOKEN cookie: protects your actions against cross-site request forgery.',
          'Browser storage: your language choice (casino.locale), and during a roulette spin a temporary record in the tab until the result is confirmed.',
          'To limit repeated sign-in and registration attempts, your IP address and email address are used only as keyed hashes. These counters are deleted automatically after about a day.',
        ],
        paragraphs: [
          'These cookies and entries are needed for the application to work. The application itself uses no analytics, advertising or tracking cookies.',
        ],
      },
      {
        heading: 'Virtual wallet, games and quizzes',
        items: [
          'Your wallet balance and a permanent history of every change: starting balance, roulette and blackjack stakes and payouts, quiz rewards.',
          'Roulette rounds: your bets, the winning number, the result and the balance after the round.',
          'Blackjack rounds: your bet, the shuffled cards, your actions, the result and the balance after the round.',
          'Quiz submissions: the answered questions, your answers, the score, whether you passed, the reward status and the time.',
        ],
        paragraphs: [
          'The coins have no monetary value, and no payment data is processed. Wallet history, rounds and quiz submissions are kept as a permanent record and are not changed afterwards.',
        ],
      },
      {
        heading: 'Deleting your account',
        paragraphs: [
          'You can delete your account in your profile with your current password. Your email address, display name and password are then replaced, your interests, display preferences and last sign-in are removed, your email links and email records are deleted, every session on every device ends, and the account can never sign in again.',
          'Your wallet history, roulette and blackjack rounds and quiz submissions stay, because the wallet must remain consistent. They are then linked only to an internal account number, without your name or address. That is pseudonymised data, not anonymous data. Copies may also remain for a time in database backups, in the service providers’ logs and in the emails stored by Brevo.',
        ],
      },
      {
        heading: 'Embedded YouTube videos',
        paragraphs: [
          'The video library of the Academy can show videos from YouTube; it may be switched off. Watching is optional, separate from accepting the Terms of Use, and never earns coins; the quizzes work without it.',
          'Nothing is loaded from YouTube until you select "Load video". The YouTube player is then loaded from youtube-nocookie.com (privacy-enhanced mode). YouTube (Google) receives data such as your IP address, information about your browser and the address of this website, and may store cookies or similar data on your device. This is governed by the Google Privacy Policy; playing videos is subject to the YouTube Terms of Service.',
        ],
        links: [
          { label: 'Google Privacy Policy', href: GOOGLE_PRIVACY_POLICY_URL },
          { label: 'YouTube Terms of Service', href: YOUTUBE_TERMS_URL },
        ],
      },
      {
        heading: 'Service providers',
        items: [
          'Vercel: hosts the web application and forwards requests to the server; it processes IP addresses and request data to do so.',
          'Render: runs the application server (Frankfurt region, EU).',
          'Neon: hosts the PostgreSQL database (AWS Europe Central 1, Frankfurt).',
          'Brevo: sends the registration and confirmation emails.',
          'Google / YouTube: plays embedded videos, only after you load one.',
        ],
        paragraphs: ['Each provider processes data under its own terms and privacy policy.'],
      },
      {
        heading: 'Your choices and rights',
        paragraphs: [
          'You can correct your display name and interests and delete your account in your profile, and use every feature without loading a video. Depending on the applicable law, you may have further rights, such as access to your data. How to exercise them will be described on this page together with the contact details.',
        ],
      },
    ],
  },
  bg: {
    version: PRIVACY_VERSION,
    updated: 'Версия 2026-12-29 (проект)',
    intro:
      'Online Casino Simulator е образователен и развлекателен симулатор на казино за пълнолетни лица на 18 и повече години. Използва виртуални монети без парична стойност: няма депозити, тегления или награди с реални пари и приложението не предлага хазарт с реални пари. Тази страница описва какви данни обработва приложението, защо и кои доставчици на услуги участват.',
    pending: [
      'Самоличността и данните за контакт на оператора',
      'Правните основания за всяка цел на обработване',
      'Колко дълго се пазят данните за профила, портфейла, игрите и тестовете, резервните копия и записите при доставчиците',
      'Как се упражняват правата, които не са достъпни в профила (например достъп и преносимост)',
      'Предаването на данни извън ЕС от доставчиците и гаранциите за него',
      'Колко дълго Brevo пази изпратените имейли и дали те се изтриват след изпращане (решение D1)',
    ],
    sections: [
      {
        heading: 'Кой отговаря',
        paragraphs: [
          'Името и данните за контакт на оператора ще бъдат публикувани на тази страница, преди да се отвори публичната регистрация. В момента публичната регистрация е затворена.',
        ],
      },
      {
        heading: 'Профил и потвърждаване на имейл',
        items: [
          'Имейл адресът, показваното име и потвърждението, че сте навършили 18 години (с времето му).',
          'Паролата ви, съхранявана само като еднопосочен хеш, никога в четим вид.',
          'Ролята, състоянието на профила и времената на регистрация, последно влизане и потвърждаване на имейла.',
          'Интересите, които изберете в профила си (по желание).',
          'Настройките ви за показване: намалено движение и звукови ефекти (по желание; докато не ги промените, важат настройката на устройството и тишината).',
          'Коя версия на Общите условия сте приели и на тази Политика за поверителност сте прочели, и кога.',
        ],
        paragraphs: [
          'Връзките за регистрация и потвърждение се изпращат по имейл чрез Brevo. Връзките се съхраняват само като хешове и се изтриват автоматично 7 дни след изтичането им. Техническият запис за имейл, включително адресът, се изтрива 1 ден след изпращането или 7 дни след неуспешен опит.',
          'Имейлите не съдържат изображения или пиксели за проследяване и показват връзките си като обикновен текст, а не като хипервръзки, които доставчикът може да пренасочва. Brevo получава адреса ви и съдържанието на имейла и пази копие на изпратените имейли според собствените си условия.',
        ],
      },
      {
        heading: 'Вход, сигурност, бисквитки и съхранение в браузъра',
        items: [
          'Бисквитка за сесията (SESSION; на публичния сайт __Host-SESSION): пази ви влезли в профила. Скриптове не могат да я четат. Сесията приключва след 30 минути без активност и най-късно след 12 часа; съхранява се в базата данни.',
          'Бисквитка XSRF-TOKEN: защитава действията ви от подправени заявки от други сайтове.',
          'Съхранение в браузъра: избраният език (casino.locale), а по време на завъртане на рулетката — временен запис в раздела, докато резултатът бъде потвърден.',
          'За да се ограничат повторните опити за вход и регистрация, IP адресът и имейл адресът ви се използват само като хешове с таен ключ. Тези броячи се изтриват автоматично след около един ден.',
        ],
        paragraphs: [
          'Тези бисквитки и записи са необходими за работата на приложението. Самото приложение не използва бисквитки за анализ, реклама или проследяване.',
        ],
      },
      {
        heading: 'Виртуален портфейл, игри и тестове',
        items: [
          'Балансът на портфейла и постоянна история на всяка промяна: начален баланс, залози и печалби от рулетка и блекджек, награди от тестове.',
          'Игри на рулетка: залозите ви, печелившото число, резултатът и балансът след играта.',
          'Рундове на блекджек: залогът ви, разбърканите карти, действията ви, резултатът и балансът след рунда.',
          'Подадени тестове: отговорените въпроси, вашите отговори, резултатът, дали сте издържали, състоянието на наградата и времето.',
        ],
        paragraphs: [
          'Монетите нямат парична стойност и не се обработват платежни данни. Историята на портфейла, игрите и подадените тестове се пазят като постоянен запис и не се променят след това.',
        ],
      },
      {
        heading: 'Изтриване на профила',
        paragraphs: [
          'Можете да изтриете профила си от страницата на профила с текущата си парола. Тогава имейл адресът, показваното име и паролата се заменят, интересите, настройките за показване и последното влизане се премахват, връзките и записите за имейли се изтриват, всички сесии на всички устройства приключват и с профила вече не може да се влезе.',
          'Историята на портфейла, игрите на рулетка и блекджек и подадените тестове остават, защото портфейлът трябва да остане непротиворечив. Те вече са свързани само с вътрешен номер на профила, без име или адрес. Това са псевдонимизирани, а не анонимни данни. Копия може да останат известно време и в резервните копия на базата данни, в записите на доставчиците и в имейлите, съхранявани от Brevo.',
        ],
      },
      {
        heading: 'Вградени видеа от YouTube',
        paragraphs: [
          'Видеотеката на Академията може да показва видеа от YouTube; тя може да е изключена. Гледането е по желание, отделно от приемането на Общите условия и никога не носи монети; тестовете работят и без него.',
          'Нищо не се зарежда от YouTube, докато не изберете „Зареждане на видеото“. Тогава плейърът на YouTube се зарежда от youtube-nocookie.com (режим с подобрена поверителност). YouTube (Google) получава данни като IP адреса ви, информация за браузъра и адреса на този сайт и може да съхранява бисквитки или подобни данни на устройството ви. Това се урежда от Политиката за поверителност на Google; гледането на видеа е предмет на Общите условия на YouTube.',
        ],
        links: [
          { label: 'Политика за поверителност на Google', href: GOOGLE_PRIVACY_POLICY_URL },
          { label: 'Общи условия на YouTube', href: YOUTUBE_TERMS_URL },
        ],
      },
      {
        heading: 'Доставчици на услуги',
        items: [
          'Vercel: хоства уеб приложението и препраща заявките към сървъра; за целта обработва IP адреси и данни за заявките.',
          'Render: изпълнява сървъра на приложението (регион Франкфурт, ЕС).',
          'Neon: хоства базата данни PostgreSQL (AWS Europe Central 1, Франкфурт).',
          'Brevo: изпраща имейлите за регистрация и потвърждение.',
          'Google / YouTube: възпроизвежда вградените видеа, само след като заредите някое.',
        ],
        paragraphs: ['Всеки доставчик обработва данните според собствените си условия и политика за поверителност.'],
      },
      {
        heading: 'Вашият избор и права',
        paragraphs: [
          'Можете да коригирате показваното си име и интересите си и да изтриете профила си от страницата на профила, както и да ползвате всички функции, без да зареждате видео. В зависимост от приложимото право може да имате и други права, например достъп до данните ви. Как да ги упражните ще бъде описано на тази страница заедно с данните за контакт.',
        ],
      },
    ],
  },
}
