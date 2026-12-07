# NOTES (карта проекта для разработки)

AssetsAdditions: клиентский аддон NeoForge 1.21.1 для GeckoLib 4.9.3. modid `assets_additions`, пакет `com.assetsadditions`, автор saiYa, MIT.
Всё делается по именам файлов и костей, без API. Сборка: GitHub Actions (локально без библиотек компилировать нельзя, `javac -proc:none` проверяет только синтаксис).

## Где что лежит (`src/main/java/com/assetsadditions`, с шага 2)
- `AssetsAdditions` — вход мода, регистрирует движки (`Engines.register(new GeckoLibEngine())`).
- `core/` — общее ядро, ничего не знает про GeckoLib: `PackFx` (константы, лог), `PackFxConfig`, `PackFxCommand`, `PackFxReloadListener`, `TextureInspector` (файлы-компаньоны `_e/_t/_iet/_idt`, правила в mcmeta), `TextureCheck`, `NearGlow` (правила near/health, кривые), `BoneAnimations`, `ArmorSets`, `ElytraTextures`, `HoodToggle`, `CapePhysics`, `IrisCompat`.
  - `core/engine/` — `Engine` (интерфейс движка) и `Engines` (реестр): что ядро спрашивает у движка (сброс кэшей, пересоздание текстур, есть ли модель/анимация).
  - `core/render/` — рендер-типы ванили (`PackRenderTypes`, `HandGlowType`, `ArmorGlowType`), годятся любому движку.
  - `core/cit/` — правила переименования (`CitRules`, `CitContext`, `SpawnBiomeStore`); знают только сущности, блоки и стеки.
  - `core/compat/` — Female Gender Mod. `core/gui/` — окно настроек.
- `geckolib/` — движок GeckoLib: `GeckoLibEngine`, `GeoCit` (что рисует GeckoLib-рендерер → правилам ядра), `TextureReloadFix`; `geckolib/layer/` — слои (`PackEmissiveGeoLayer`, `PackTranslucentGeoLayer`, `PackDynamicTextureGeoLayer`, `PackBonesGeoLayer`, `PackFgmBreastGeoLayer`, `PackTrackerGeoLayer`, `RuleHolder`, `DebugGizmos`).
- `mixin/` — миксины общего назначения (плащ, элитры, предметы, FGM); `mixin/geckolib/` — миксины, нацеленные на GeckoLib (в `assets_additions.mixins.json` как `geckolib.<Имя>`).
- `azurelib/` — движок AzureLib (необязательный, грузится только если мод есть): `AzureLibEngine`, `TextureAccess`, `azurelib/layer/PackEmissiveAzLayer`; `mixin/azurelib/` применяются через `PackMixinPlugin` (миксины `azurelib.*` только при установленном azurelib).
- Новый движок (AzureLib, Java-модели) = новый пакет рядом с `geckolib/` + класс `XEngine implements Engine` + регистрация в `AssetsAdditions`, ядро не трогаем.

## Ресурсы
- `assets/assets_additions/lang/{ru_ru,en_us}.json` — тексты меню (ключи `assets_additions.gui.*`). Иконки и логотип: `textures/gui/`. Заглушки сгенерированы, заменяются по имени файла.
- README.md — пользовательская документация (разделы 1–8). При изменении настроек обновлять раздел 7.

## Правила работы
- Версия в `gradle.properties` (`modVersion`), каждый раз отдавать полный zip.
- Отложено: `/assetsadditions help` на русском через lang, аватар мода в архив, пример ресурспака, Iron's Spells, система эффектов костей `geo*`, Strut, порт на Fabric.

- BoneAnimations.java: bone animation files assets_packfx/bones/<item>.json (effects added to bone pose in PackBonesGeoLayer.applyAnimations, restored after draw)

## Добавить скоро (решено пользователем, пока не делаем)
Условия для свечения (`.png.mcmeta`, напр. `darkGlow`, `nearGlow`) и для `when` у анимированных костей. Всё клиентское, считается по факту отрисовки, кешируется раз в 5-10 тиков, только если правило есть.

**Игрок**
- Состояния: здоровье ниже порога, сытость, воздух под водой, горение, скорость падения, езда на маунте, блок щитом, зарядка лука/арбалета (по желанию, не все сразу).
- Эффекты зелий (`effect:<id>`, с уровнем).
- Замечание: у каждого мода свои названия анимаций (даже базовых), поэтому условия по ИМЕНИ анимации ненадёжны, лучше брать состояния игрока.

**Окружение**
- Время суток / фаза луны / погода.
- Измерение (любое по id); высота над уровнем моря.
- Свет (блочный/небесный/общий, параметры `dark`, `bright`, `min`, `source`: sky/block/both) - "имба": настраиваемо по отдельности и поддержка нескольких условий сразу (комбинации).
- Биом как условие анимации/свечения.
- НЕ делаем: блок под ногами (мало смысла), жидкости рядом (бьёт по оптимизации).

**Сущности**
- `near:<моб или #тег>` с радиусом и плавным нарастанием (меч из Хоббита); работает и для игроков (для других игроков нужна серверная часть).
- Игрок/враждебный моб/босс рядом; число врагов рядом (свечение растёт с числом).
- НЕ делаем: взгляд моба на игрока (дорого, как Weeping Angel), прицел.
- Общий переключатель и лимит радиуса в настройках.

**Таймеры**
- Затухающее свечение после действия (недавний удар/урон/использование).
- НЕ делаем: комбо, "пробуждение" при взятии в руку.

**После серверной части**
- Зачарования, прочность как условие, компоненты предмета, надетый комплект, имя предмета (CIT уже есть), статистика, ачивки, владелец моба, настоящий биом появления, NBT.
- Синхронизация состояния капюшона и условий между игроками; для предметов других игроков.
- Для модов: условия `nbt.<путь>`, `stat.<имя>`, серверный datapack для включения правил.
- Таймер "недавнее действие" для модовых событий.

Не добавляем: зачарования (пока), прочность (пока), количество в стопке (не уверен).
- nearGlow (NearGlow.java + TextureInspector.nearGlow), elytraPriority (ElytraTextures.resolve) -- done in 1.10.0

## Пайплайн (актуально на 16.11.2026; каждый шаг отдельная версия, владелец тестирует перед следующим)

**Сделано**
- Шаги 1-5 прежнего плана (полировка, кости мобов и блоков, один режим руки, баг анимированных текстур, оптимизация), чекпоинт 1.11.16.
- Превращение в AssetsAdditions: 1 переименование (1.0.0), 2 общее ядро (1.0.1), 3 GeckoLib как модуль-движок (1.0.2).
- AzureLib 3.2.8: 4a свечение `_e` (1.0.3), 4b FGM (1.0.4), 4c `_t` + `_iet`/`_idt` + правила (1.0.5), 4d кости: geo-кости и анимированные (1.0.6/1.0.7).

**Дальше, по порядку**
- 4e. AzureLib: разобраться с `geobelt` на Samurai Dynasty (кость пропадает; в 1.0.7 добавлена строка `Belt (AzureLib)` в verbose-логе, нужен лог).
- 4f. AzureLib: правила переименования (CIT) для предметов, брони, мобов, блоков; `Engine.hasModel/hasAnimation` через кэш AzureLib; проверки в `/assetsadditions check`.
- 4g. AzureLib: свечение предмета в руке с Iris, авто-полупрозрачность по `translucent` в mcmeta, починка анимированных текстур и команда `/assetsadditions textures`, оси `DebugGizmos`, проверка костей в `check`.
- 4h. Сделать GeckoLib необязательным (сейчас обязателен): мод запускается с любым из движков или без них; миксины движков через `PackMixinPlugin`.
- 5. Java-модели (`HumanoidModel` через `IClientItemExtensions`, как броня Born in Chaos): 5a броня: свечение `_e`, `_t`, `_iet`/`_idt`, правила `near`/`health` (отдельный проход с типом рендера со сдвигом глубины); 5b кости по именам `ModelPart` для анимированных костей (особые `geo`-кости только если они есть в модели); 5c предметы и мобы на Java-моделях. Не дублируем то, что делает CIT Resewn (замена текстур и моделей по правилам предметов).
- 6. Полировка трёх движков: один и тот же пак выглядит одинаково везде; замеры FPS на сценах с мобами и бронёй; проверки в `check` для каждой функции; удаление неиспользуемого; README и NOTES.
- 7. ЧЕКПОИНТ (zip + тег) и релиз на Fabric.
- 8. Новые фишки и правила (список «Добавить скоро»: биом/эффект/время, несколько динамических слоёв, генерация `_t` из основной текстуры), серверная часть.
- 9. Strut (https://github.com/sandyymandy/Strut, только Fabric, проект ранний): смотреть после Fabric-версии.
- 10. Отдельные моды намного позже (экспортёр моделей, ноги/туловище от первого лица).

Постоянные правила: каждая функция получает проверку в `verboseLog` и в `/assetsadditions check`; в каждом обновлении удаляем неиспользуемое; архив проекта присылаем с каждой версией.

## Идеи для отдельных модов (намного позже, после Fabric и новых фишек)
- **Экспортёр моделей брони и оружия в geo** (Java `LayerDefinition` → `.geo.json`, только поза покоя, анимации не переносим). Отдельный мод, строго после общего мода. Подмена модели в игре — отдельный вопрос, смотреть EMF и не повторять его.
- **Мод «видеть ноги/туловище от первого лица».** Рисует только ноги и туловище, руки и рендер руки не трогает (чтобы не ломать совместимость с нашим модом и другими, в отличие от First Person Model-подобных). Два режима камеры: ванильный и привязанный к голове (для анимаций). Идёт после общего мода, до или после экспортёра (решить позже).

## Правила работы (от владельца проекта)
- Каждая новая фишка сразу получает проверку в `verboseLog` (что нашлось, что рассчитано, что нарисовано), чтобы не делать отдельные тестовые сборки для диагностики.
- Одна задача за раз. Без тяжёлых решений и костылей. Сборку присылать архивом при каждой версии.
- Проверка компиляции: ошибки в собственных классах не скрывать (только унаследованные от GeckoLib/Minecraft).
- `/assetsadditions check` (1.11.9) проверяет и текстуры (`TextureCheck`: mcmeta-секции, правила, `_e/_t/_iet/_idt`, размеры) и наборы брони (`ArmorSets.problems`). Каждая новая фишка обязана получить проверку в `check` сразу при добавлении.
- Окно настроек (1.11.11): акцент красный; иконки разделов ванильные предметы (броня железный нагрудник, плащ и элитры элитры, CIT алмазная кирка, Female Gender Mod мак, для авторов книга и перо), в ассетах их нет; логотип-заглушка `textures/gui/config_logo_icon.png` (в шапке и у «Основные»), заменить, когда будет готов настоящий.
- Производительность правил (1.11.11): одинаковые правила разных текстур объединяются (один поиск на носителя), слой не ищет мобов, если свечение далеко/выключено; в verbose-логе раз в 5 с строка `nearGlow cost ...`.
- Правило владельца (15.11.2026): в каждом следующем обновлении удалять неиспользуемые части мода (код, ассеты, ключи lang, настройки), которые встретились при работе.
- Кости (1.11.13): анимированные кости работают для мобов (`bones/entity/<id>.json`) и блоков (`bones/block/<id>.json`). Не покрыто: `GeoObjectRenderer` (произвольные объекты), по запросу.
- Анимированные текстуры (1.11.15): автоисправление после перезагрузки ресурсов теперь два прохода (через 10 и 80 тиков), пересоздаёт все известные текстуры с анимацией, как команда `/assetsadditions textures`. Если «выключить и включить РП» всё ещё ломает свечение, нужен лог с verbose: строки `Texture ... after reload`, `Recreating texture`, `Rebuilt N animated texture(s)`.
- Оптимизация (1.11.16): `TextureInspector.companions(texture)` один раз на текстуру (и на перезагрузку ресурсов) хранит, какие есть `_e`/`_iet`/`_idt`/`_t`, и их id; ключ правил без склейки строк. Слои больше не строят id файлов каждый кадр. Удалён лишний импорт в окне настроек.
- ЧЕКПОИНТ 1.11.16 (15.11.2026): `/root/checkpoints/AssetsAdditions-1.11.16-checkpoint.zip`. Пункты 1-5 плана сделаны и проверены владельцем, кости мобов и блоков тоже. Дальше: превращение в AssetsAdditions.

- ПЕРЕИМЕНОВАНИЕ (шаг 1 превращения в AssetsAdditions): мод AssetsAdditions, id `assets_additions`, пакет `com.assetsadditions`, команда `/assetsadditions`, jar `assetsadditions-1.21.1-1.0.0.jar`, версия 1.0.0. Папка в ресурспаке `assets/<namespace>/assets_packfx/...` и секция `assets_packfx` в `.png.mcmeta` (`PackFx.PACK`). Старые имена (`geckolib_packfx`) не поддерживаются: мод не выходил. Дальше: шаг 2 вынос ядра, 3 GeckoLib-движок, 4 AzureLib (AzureLib 3.2.8, id `azurelib`, API другой: конвейер `AzRendererPipeline`, свечение `_glowmask`), 5 Java-модели (броня Born in Chaos на `HumanoidModel`).
- Шаг 2 (1.0.1): ядро вынесено в `core`, GeckoLib в `geckolib`, `CitRules` и перезагрузка/команда `textures` работают через `Engines`. Поведение не менялось; ядро не импортирует `software.bernie`.
- Шаг 3 (1.0.2): GeckoLib стал полноценным модулем: `Engine.init` (подписка на события, проверка версии в логе) вызывается из `Engines.register(engine, modBus)`; в `AssetsAdditions` и `core` больше нет упоминаний GeckoLib. Поведение не менялось.
- Шаг 4a (1.0.3): AzureLib, только свечение `_e` (`_e` вместо `_glowmask`, keepBase, сила/дистанция/пульс, глубина брони). Ещё не сделано для AzureLib: `_t`, `_iet`/`_idt`, правила, кости, CIT, FGM, свечение в руке с Iris. Зависимость: `mod.azure.azurelib:azurelib-neo-1.21.1:3.2.8` (maven.azuredoom.com/mods), compileOnly.
- Шаг 4b (1.0.4): AzureLib, FGM: `azurelib/layer/PackFgmBreastAzLayer` читает данные FGM в `preRender`, а кости `fgmbreast_l/r` позируются в `AzArmorModelRendererMixin` прямо перед отрисовкой каждой кости (анимация AzureLib идёт после `preRender` слоёв и затёрла бы позу). Та же математика, что у GeckoLib; `hide_bones` из конфигов FGM тоже работает.
- Шаг 4c (1.0.5): AzureLib: `_t` (`PackTranslucentAzLayer`), `_idt` (`PackDynamicTextureAzLayer`), `_iet` и legacy nearGlow (`PackEmissiveAzLayer(true)`), правила через `AzRules` (кто владелец правила, затухание, проход модели одним буфером). Порядок слоёв как у GeckoLib: idt, _e, iet, _t, FGM. Не сделано для AzureLib: кости из `bones/*.json`, CIT, свечение в руке с Iris, перестройка анимированных текстур (`/assetsadditions textures`).
- Шаг 4d (1.0.6): AzureLib: кости. `azurelib/PackBonesAz` (geobelt/geohood/geopants/geocape, наборы брони, анимированные кости брони, предметов, мобов, блоков). AzureLib играет анимацию после слоёв, поэтому `AzModelRendererMixin` сообщает начало прохода (`begin`) и первую кость (`beforeBones`), а `PackBonesAzLayer` в конце возвращает кости (`end`). Всё идемпотентно (лишние проходы свечения/_t). Не перенесено: оси `DebugGizmos` (чат-отчёт `debugBones` перенесён).
- 1.0.7: README переписан (таблица «что где работает», быстрый старт, установка); в `PackBonesAz` добавлена строка `Belt (AzureLib)` в verbose-логе для разбора пропажи `geobelt`.
- 1.0.8: в verbose-логе строка `Belt cubes (AzureLib)` в момент отрисовки кубов geobelt (буфер, render type, позиция) для разбора пропажи пояса.
- 1.0.9: в verbose-логе строка `Bones drawn (AzureLib)` — порядок обхода костей прохода брони с флагами hidden/childrenHidden (разбор пропажи geobelt в проходе штанов).
- 1.0.10: трассировка `Bones drawn (AzureLib)` расширена: модель, верхние кости, режим частей, списки детей, где рисуются кубы.
- 1.0.11: ИСПРАВЛЕНО geobelt (и родители капюшона, юбок, плаща) на AzureLib: `AzBone.getParent()` указывает в исходную модель, а не в копию слота, поэтому скрытие детей снималось не у той кости. Родители теперь ищутся по спискам детей рисуемой модели. Трассировка 1.0.9-1.0.10 пока оставлена, уберём после проверки.
- 1.0.12 (шаг 4f): CIT на AzureLib. `AzRendererConfigCitMixin` (текстура и модель через `AzRendererConfig.textureLocation/modelLocation(Entity, T)`: их вызывают рендереры, провайдер модели и слои), `AzAnimatorCitMixin` (файл анимаций в `AzAnimator.getAnimation`), `AzArmorRendererPipelineMixin` (запись текстуры для элитр и модели для наборов), `AzCit.matchFor` (сущность / блок / стек), `AzureLibEngine.hasModel/hasAnimation` (для `/assetsadditions check`). Убран тип правил `geckolib` (остались `item`/`armor`, `entity`, `block`, `elytra`). Иконки предметов (`ItemRendererMixin`) от движка не зависят. Не покрыто: AzSimple-конфиги (`AzSimpleAnimationResolver`), у них своя функция файла анимаций.
- 1.0.13: CIT на AzureLib не менял вид, потому что render type конфига строится один раз из исходной текстуры и рисует именно им. `AzRendererConfigCitMixin` теперь подменяет и `getRenderType` (`AzCit.retarget`: тот же вид render type для новой текстуры; неизвестный вид остаётся как есть).
- 1.0.14 (шаг 4g, часть 1): анимированные текстуры после перезагрузки ресурсов и `/assetsadditions textures` на AzureLib. `TextureReloadFix` вынесен в ядро (`core`, экземпляр на движок, различия в `Kinds`: анимируемая и свечная текстуры), у GeckoLib и AzureLib по экземпляру (`GeckoLibEngine.TEXTURES`, `AzureLibEngine.TEXTURES`). `AzAnimatableTextureReloadMixin` как у GeckoLib: сброс состояния анимации при загрузке, загрузка как обычной текстуры без анимации. У AzureLib своя замена SimpleTexture на AnimatableTexture в `TextureManagerMixin` (кеш чистится при reload), поэтому случай «анимация появилась» она закрывает сама.
- 1.0.15: свечение (`_e`) анимированной текстуры после F3+T и `/assetsadditions textures` оставалось статичным (AzureLib). Свечные текстуры теперь пересоздаются ещё раз через 15 тиков после пересоздания основных (`TextureReloadFix.releaseAnimatedGlow`), когда основная уже загружена с новой анимацией; свечная текстура определяется и по имени класса (`Glow`). Подробный лог (verbose): класс найденной свечной текстуры, сколько освобождено. Работает и для GeckoLib.
- 1.0.16: (1) geocape на AzureLib дёргался: `armor.partialTick()` у AzureLib одинаков для всех кадров тика, физика плаща и анимации костей шли шагами раз в тик. Теперь `PackBonesAz.partial` берёт долю тика у самой игры (verbose: `Partial tick (AzureLib)` с обоими значениями). (2) Шаг 4g: свечение предмета в первом лице с Iris на AzureLib: `HandContext` (ItemRendererMixin запоминает ItemDisplayContext), `PackEmissiveAzLayer` рисует свечение `HandGlowType` через `AzRules.drawPass`. Освещение не меняется (у AzureLib нет известного метода света в контексте), сила свечения меняет цвет. Verbose: `glow of … in the first person hand`.
- 1.0.17: `/assetsadditions check` находит файл настроек текстуры с именем `foo.mcmeta` вместо `foo.png.mcmeta` (игра его не читает, правило молча не работало; так было с `kunai.mcmeta` пользователя).
- 1.0.18 (шаг 4g): авто-полупрозрачность на AzureLib: `AzRendererConfigCitMixin.getRenderType` заменяет cutout-вид render type (`AzCit.isCutout`: entityCutout, entityCutoutNoCull, ZOffset, armorCutoutNoCull) на `entityTranslucent`, если текстура (после правил переименования) полупрозрачная или `"translucent": true` в `.png.mcmeta`; не трогает текстуры с `_t` и чужие виды. Verbose: `The render type of … is made translucent (AzureLib)`.
