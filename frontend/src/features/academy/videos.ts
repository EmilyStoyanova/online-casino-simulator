import type { LearningTopic } from '../../types/learning'

/**
 * The Academy's video library: optional educational resources played with YouTube's embedded player.
 *
 * A static list on purpose: video metadata is not secret and changes rarely. Nothing links a video to a quiz
 * or to coins: watching is never required and never rewarded (YouTube API Services policy). Every id was
 * checked on 2026-12-12 with YouTube's oEmbed endpoint (the video exists and allows embedding, published by
 * the credited channel); the titles and descriptions are our own summaries.
 */

export interface AcademyVideo {
  /** The YouTube video id (11 characters). */
  youtubeId: string
  topic: LearningTopic
  /** Spoken language of the video. */
  language: 'en' | 'bg'
  channel: string
  titleEn: string
  titleBg: string
  descriptionEn: string
  descriptionBg: string
}

export const ACADEMY_TOPICS: readonly LearningTopic[] = ['SPORTS', 'AUTOMOTIVE', 'GEOGRAPHY']

export const TOPIC_LABELS = {
  SPORTS: 'academy.topic.SPORTS',
  AUTOMOTIVE: 'academy.topic.AUTOMOTIVE',
  GEOGRAPHY: 'academy.topic.GEOGRAPHY',
} as const satisfies Record<LearningTopic, string>

export const LANGUAGE_LABELS = { en: 'academy.language.en', bg: 'academy.language.bg' } as const

export const ACADEMY_VIDEOS: readonly AcademyVideo[] = [
  {
    youtubeId: 'VdHHus8IgYA',
    topic: 'SPORTS',
    language: 'en',
    channel: 'TED-Ed',
    titleEn: 'The ancient origins of the Olympics',
    titleBg: 'Древният произход на Олимпийските игри',
    descriptionEn: 'How the games at Olympia began and what the modern Games took from them.',
    descriptionBg: 'Как започват игрите в Олимпия и какво заимстват от тях модерните игри.',
  },
  {
    youtubeId: 'm57cimnJ7fc',
    topic: 'SPORTS',
    language: 'en',
    channel: 'TED-Ed',
    titleEn: 'The physics of a curving free kick',
    titleBg: 'Физиката на завъртения пряк свободен удар',
    descriptionEn: 'Why a spinning football bends in the air: the Magnus effect.',
    descriptionBg: 'Защо въртящата се топка завива във въздуха: ефектът на Магнус.',
  },
  {
    youtubeId: 'RaGUW1d0w8g',
    topic: 'SPORTS',
    language: 'en',
    channel: 'TED-Ed',
    titleEn: 'How physics changed the high jump',
    titleBg: 'Как физиката промени скока на височина',
    descriptionEn: 'The Fosbury Flop and the centre of mass passing below the bar.',
    descriptionBg: 'Техниката „Фосбъри“ и центърът на тежестта, който минава под летвата.',
  },
  {
    youtubeId: 'ZQvfHyfgBtA',
    topic: 'AUTOMOTIVE',
    language: 'en',
    channel: 'Animagraffs',
    titleEn: 'How a car engine works',
    titleBg: 'Как работи автомобилният двигател',
    descriptionEn: 'The four-stroke cycle and the main parts of an engine, animated in detail.',
    descriptionBg: 'Четиритактовият цикъл и основните части на двигателя в подробна анимация.',
  },
  {
    youtubeId: 'o1ED4FQjDGk',
    topic: 'AUTOMOTIVE',
    language: 'en',
    channel: 'Animagraffs',
    titleEn: 'How a manual transmission and clutch work',
    titleBg: 'Как работят ръчната скоростна кутия и съединителят',
    descriptionEn: 'Gears, shafts and the clutch that connects and disconnects the engine.',
    descriptionBg: 'Предавки, валове и съединителят, който свързва и разединява двигателя.',
  },
  {
    youtubeId: 'zenMEj0cAC4',
    topic: 'AUTOMOTIVE',
    language: 'en',
    channel: 'Engineering Explained',
    titleEn: 'How turbochargers work',
    titleBg: 'Как работят турбокомпресорите',
    descriptionEn: 'How exhaust gases drive a turbine that pushes more air into the engine.',
    descriptionBg: 'Как отработените газове задвижват турбина, която вкарва повече въздух в двигателя.',
  },
  {
    youtubeId: '93LLwiMjDko',
    topic: 'GEOGRAPHY',
    language: 'en',
    channel: 'CrashCourse',
    titleEn: 'What is geography?',
    titleBg: 'Какво е география?',
    descriptionEn: 'An introduction to how geographers study places, people and the planet.',
    descriptionBg: 'Въведение в това как географите изучават местата, хората и планетата.',
  },
  {
    youtubeId: 'CDEj62HGNkk',
    topic: 'GEOGRAPHY',
    language: 'en',
    channel: 'CrashCourse',
    titleEn: 'How rivers shape the landscape',
    titleBg: 'Как реките оформят релефа',
    descriptionEn: 'Erosion, transport and deposition, and why rivers meander.',
    descriptionBg: 'Ерозия, пренос и отлагане и защо реките меандрират.',
  },
  {
    youtubeId: 'SbIpWHQI-tE',
    topic: 'GEOGRAPHY',
    language: 'en',
    channel: 'TED-Ed',
    titleEn: 'The moving continents',
    titleBg: 'Движещите се континенти',
    descriptionEn: 'Plate tectonics and how continents drift apart and collide over time.',
    descriptionBg: 'Тектониката на плочите и как континентите се раздалечават и сблъскват с времето.',
  },
]

export function findVideo(youtubeId: string | undefined): AcademyVideo | undefined {
  return ACADEMY_VIDEOS.find((video) => video.youtubeId === youtubeId)
}
