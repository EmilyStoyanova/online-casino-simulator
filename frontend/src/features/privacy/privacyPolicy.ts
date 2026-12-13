import type { Locale } from '../../i18n/locales'

export const GOOGLE_PRIVACY_POLICY_URL = 'https://policies.google.com/privacy'
export const YOUTUBE_TERMS_URL = 'https://www.youtube.com/t/terms'

export interface PrivacySection {
  readonly heading: string
  readonly paragraphs?: readonly string[]
  readonly items?: readonly string[]
  readonly links?: readonly { readonly label: string; readonly href: string }[]
}

export interface PrivacyPolicy {
  readonly updated: string
  readonly intro: string
  readonly sections: readonly PrivacySection[]
}

/**
 * The privacy policy text, one document per language (the `Record` makes both required). It describes only
 * what the application does today (checked against the code, 2026-12-13). The operator's identity and
 * contact, the legal grounds and the retention of account, wallet, game and quiz data are not decided yet:
 * the text says so instead of inventing them (docs/plans/week-07-08-learning.md, "Open before a public
 * deployment").
 */
export const PRIVACY_POLICY: Readonly<Record<Locale, PrivacyPolicy>> = {
  en: {
    updated: 'Last updated: 13 December 2026',
    intro:
      'Online Casino Simulator is an educational simulator that uses virtual coins with no monetary value. This page describes which data the application processes, why, and which service providers are involved. It describes the application as it works today and will be updated when it changes.',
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
        ],
        paragraphs: [
          'Registration and confirmation links are sent by email through Brevo. The links are stored only as hashes and are deleted automatically 7 days after they expire. The technical record of an email, including the address, is deleted 1 day after sending, or 7 days after a failed attempt.',
          'Brevo receives your address and the content of the email and keeps a copy of sent emails under its own terms. In the formatted version of the email, Brevo routes the links through its own redirect address (click tracking); the link printed as text is direct. No tracking pixel is added.',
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
          'Your wallet balance and a permanent history of every change: starting balance, roulette stakes and payouts, quiz rewards.',
          'Roulette rounds: your bets, the winning number, the result and the balance after the round.',
          'Quiz submissions: the answered questions, your answers, the score, whether you passed, the reward status and the time.',
        ],
        paragraphs: [
          'The coins have no monetary value, and no payment data is processed. Wallet history, rounds and quiz submissions are kept as a permanent record and are not changed afterwards.',
        ],
      },
      {
        heading: 'Embedded YouTube videos',
        paragraphs: [
          'The video library of the Academy shows videos from YouTube. Watching them is optional and never earns coins; the quizzes work without them.',
          'Nothing is loaded from YouTube until you select "Load video". The YouTube player is then loaded from youtube-nocookie.com (privacy-enhanced mode). YouTube (Google) receives data such as your IP address, information about your browser and the address of this website, and may store cookies or similar data on your device. This is governed by the Google Privacy Policy; playing videos is subject to the YouTube Terms of Service. The "Watch on YouTube" link opens youtube.com directly.',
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
          'You can use every feature without loading a video. Depending on the applicable law, you may have rights such as access to, correction or deletion of your data. How to exercise them, how long account, wallet, game and quiz data are kept, and the legal grounds for the processing will be described on this page before public registration opens.',
        ],
      },
    ],
  },
  bg: {
    updated: 'Последна актуализация: 13 декември 2026 г.',
    intro:
      'Online Casino Simulator е образователен симулатор с виртуални монети без парична стойност. Тази страница описва какви данни обработва приложението, защо и кои доставчици на услуги участват. Тя описва приложението такова, каквото е днес, и ще бъде обновявана при промени.',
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
        ],
        paragraphs: [
          'Връзките за регистрация и потвърждение се изпращат по имейл чрез Brevo. Връзките се съхраняват само като хешове и се изтриват автоматично 7 дни след изтичането им. Техническият запис за имейл, включително адресът, се изтрива 1 ден след изпращането или 7 дни след неуспешен опит.',
          'Brevo получава адреса ви и съдържанието на имейла и пази копие на изпратените имейли според собствените си условия. Във форматирания вариант на имейла Brevo пренасочва връзките през собствен адрес (проследяване на кликвания); връзката, изписана като текст, е директна. Не се добавя пиксел за проследяване.',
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
          'Балансът на портфейла и постоянна история на всяка промяна: начален баланс, залози и печалби от рулетка, награди от тестове.',
          'Игри на рулетка: залозите ви, печелившото число, резултатът и балансът след играта.',
          'Подадени тестове: отговорените въпроси, вашите отговори, резултатът, дали сте издържали, състоянието на наградата и времето.',
        ],
        paragraphs: [
          'Монетите нямат парична стойност и не се обработват платежни данни. Историята на портфейла, игрите и подадените тестове се пазят като постоянен запис и не се променят след това.',
        ],
      },
      {
        heading: 'Вградени видеа от YouTube',
        paragraphs: [
          'Видеотеката на Академията показва видеа от YouTube. Гледането им е по желание и никога не носи монети; тестовете работят и без тях.',
          'Нищо не се зарежда от YouTube, докато не изберете „Зареждане на видеото“. Тогава плейърът на YouTube се зарежда от youtube-nocookie.com (режим с подобрена поверителност). YouTube (Google) получава данни като IP адреса ви, информация за браузъра и адреса на този сайт и може да съхранява бисквитки или подобни данни на устройството ви. Това се урежда от Политиката за поверителност на Google; гледането на видеа е предмет на Общите условия на YouTube. Връзката „Гледайте в YouTube“ отваря директно youtube.com.',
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
          'Можете да ползвате всички функции, без да зареждате видео. В зависимост от приложимото право може да имате права като достъп до данните ви, коригирането или изтриването им. Как да ги упражните, колко дълго се пазят данните за профила, портфейла, игрите и тестовете и правните основания за обработването ще бъдат описани на тази страница, преди да се отвори публичната регистрация.',
        ],
      },
    ],
  },
}
