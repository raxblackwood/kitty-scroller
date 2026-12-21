// 20 s vertical brag video. Storyboard: ../brag-output/brag-plan.md.
// 120 BPM: one beat = 15 frames, every cut lands on a beat.
import { loadFont } from "@remotion/google-fonts/BricolageGrotesque";
import { Audio } from "@remotion/media";
import React from "react";
import {
  AbsoluteFill,
  Easing,
  Img,
  interpolate,
  Sequence,
  staticFile,
  useCurrentFrame,
} from "remotion";

const { fontFamily } = loadFont("normal", {
  weights: ["500", "800"],
  subsets: ["latin"],
});

// Play Store listing palette
const INK = "#1A1325";
const PAPER = "#FFFCF5";
const YELLOW = "#FFD43B";
const BLUE = "#8EC5FF";
const MINT = "#5FD9A6";
const LAVENDER = "#C5B8FA";
const DOOM = "#2A1F3D";
const CREAM = "#FDE2B3";
const STRIPE = "#F5CB8E";
const WOOD = "#8B4F25";

const BEAT = 15;
const at = (beat: number) => Math.round(beat * BEAT);
const clamp = { extrapolateLeft: "clamp", extrapolateRight: "clamp" } as const;
const pop = Easing.bezier(0.34, 1.56, 0.64, 1);
const snap = Easing.bezier(0.16, 1, 0.3, 1);
const enter = (f: number, start: number, dur = 10, easing = pop) =>
  interpolate(f, [start, start + dur], [0, 1], { ...clamp, easing });

const sticker = (
  background: string,
  radius = 40,
  shadow = 12,
): React.CSSProperties => ({
  background,
  border: `6px solid ${INK}`,
  borderRadius: radius,
  boxShadow: `${shadow}px ${shadow}px 0 ${INK}`,
});

const Pop: React.FC<{
  at: number;
  children: React.ReactNode;
  style?: React.CSSProperties;
}> = ({ at: start, children, style }) => {
  const t = enter(useCurrentFrame(), start);
  return (
    <span
      style={{
        display: "inline-block",
        opacity: t > 0 ? 1 : 0,
        scale: String(0.5 + 0.5 * t),
        translate: `0px ${(1 - t) * 60}px`,
        ...style,
      }}
    >
      {children}
    </span>
  );
};

// Tag pill + headline, words popping in one after another.
const Headline: React.FC<{
  tag?: string;
  text: string;
  start: number;
  color?: string;
  size?: number;
}> = ({ tag, text, start, color = INK, size = 100 }) => (
  <div
    style={{ position: "absolute", left: 80, top: 260, width: 920, fontFamily }}
  >
    {tag ? (
      <Pop at={start}>
        <div
          style={{
            background: INK,
            color: YELLOW,
            fontWeight: 800,
            fontSize: 38,
            letterSpacing: 5,
            padding: "14px 32px",
            borderRadius: 40,
            rotate: "-2deg",
            marginBottom: 26,
          }}
        >
          {tag}
        </div>
      </Pop>
    ) : null}
    <div
      style={{
        fontWeight: 800,
        fontSize: size,
        lineHeight: 1,
        letterSpacing: -4,
        color,
      }}
    >
      {text.split(" ").map((w, i) => (
        <Pop key={i} at={start + 2 + i * 2} style={{ marginRight: "0.22em" }}>
          {w}
        </Pop>
      ))}
    </div>
  </div>
);

// ---------- the phone act (scenes 1-3, one continuous phone) ----------

const SCREEN_W = 612;
const SCREEN_H = 1212;
const REELS = [
  ["#E0566B", "#F2A36B", "#FFE0A3", "#3A1E4F"],
  ["#2E8C86", "#9BE3C2", "#FFF4C2", "#14353F"],
  ["#5B3FB8", "#E58BC8", "#FFD1E8", "#1E1240"],
  ["#1F5FA8", "#8EC5FF", "#FFE9A8", "#0F2346"],
  ["#C2563A", "#FFC46B", "#FFF0C9", "#41201A"],
];

const Reel: React.FC<{ i: number }> = ({ i }) => {
  const [top, bottom, sun, hill] = REELS[i % REELS.length];
  return (
    <svg
      width={SCREEN_W}
      height={SCREEN_H}
      viewBox={`0 0 ${SCREEN_W} ${SCREEN_H}`}
    >
      <defs>
        <linearGradient id={`sky${i}`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor={top} />
          <stop offset="1" stopColor={bottom} />
        </linearGradient>
      </defs>
      <rect width={SCREEN_W} height={SCREEN_H} fill={`url(#sky${i})`} />
      <circle
        cx={i % 2 ? 380 : 250}
        cy={560}
        r={150}
        fill={sun}
        opacity={0.9}
      />
      <polygon
        points={`0,1000 160,760 330,980 470,820 ${SCREEN_W},1000 ${SCREEN_W},${SCREEN_H} 0,${SCREEN_H}`}
        fill={hill}
        opacity={0.75}
      />
      <polygon
        points={`0,1080 220,920 420,1100 ${SCREEN_W},960 ${SCREEN_W},${SCREEN_H} 0,${SCREEN_H}`}
        fill={hill}
      />
      {[0, 1, 2].map((k) => (
        <circle
          key={k}
          cx={540}
          cy={700 + k * 110}
          r={36}
          fill={PAPER}
          opacity={0.85}
        />
      ))}
      <circle cx={70} cy={1100} r={34} fill={YELLOW} />
      <rect
        x={124}
        y={1086}
        width={200}
        height={26}
        rx={13}
        fill={PAPER}
        opacity={0.85}
      />
      <rect
        x={40}
        y={1150}
        width={360}
        height={18}
        rx={9}
        fill={PAPER}
        opacity={0.45}
      />
    </svg>
  );
};

const SWIPES = [1, 2, 3, 4, 5, 7, 9, 11, 13].map(at);
const scrollPos = (f: number) =>
  SWIPES.reduce(
    (s, t) =>
      s + interpolate(f, [t - 2, t + 6], [0, 1], { ...clamp, easing: snap }),
    0,
  );

// Curtain coverage: arrives on the drop, steps down with each swipe, closes on beat 14.
const coverage = (f: number) => {
  let c = 0.2 * enter(f, at(6), 10);
  for (const b of [7, 9, 11, 13]) c += 0.17 * enter(f, at(b), 8);
  return c + 0.12 * enter(f, at(14), 7, Easing.bezier(0.5, 0, 0.75, 0));
};

const Curtain: React.FC<{ f: number }> = ({ f }) => {
  const cov = coverage(f);
  const h = cov * SCREEN_H;
  const closed = f >= at(14);
  return (
    <>
      <div
        style={{
          position: "absolute",
          left: 0,
          top: 0,
          width: SCREEN_W,
          height: h,
          background: `repeating-linear-gradient(90deg, ${CREAM} 0 92px, ${STRIPE} 92px 102px)`,
          borderBottom: closed ? "none" : `18px solid ${WOOD}`,
          boxSizing: "border-box",
        }}
      >
        <div
          style={{
            position: "absolute",
            left: 44,
            top: 50,
            fontFamily,
            fontWeight: 800,
            fontSize: 30,
            letterSpacing: 5,
            color: WOOD,
            opacity: h > 120 ? 1 : 0,
          }}
        >
          CURTAIN DOWN
        </div>
      </div>
      {closed ? null : (
        <Img
          src={staticFile("brag/kitty_ginger_sticker.png")}
          style={{
            position: "absolute",
            left: SCREEN_W / 2 - 85,
            top: h - 40,
            width: 170,
            opacity: f >= at(6) ? 1 : 0,
            transformOrigin: "50% 0%",
            rotate: `${Math.sin(f / 7) * 5}deg`,
          }}
        />
      )}
    </>
  );
};

const Thumb: React.FC<{ f: number }> = ({ f }) => {
  const t = SWIPES.find((s) => f >= s - 6 && f < s + 6);
  if (t === undefined) return null;
  const p = interpolate(f, [t - 6, t + 6], [0, 1], { ...clamp, easing: snap });
  return (
    <div
      style={{
        position: "absolute",
        left: 260,
        top: 900 - p * 520,
        width: 92,
        height: 92,
        borderRadius: "50%",
        background: PAPER,
        opacity: 0.55 * Math.sin(Math.PI * p),
        boxShadow: `0 0 0 10px rgba(255,252,245,0.25)`,
      }}
    />
  );
};

const LimitSticker: React.FC<{ f: number }> = ({ f }) => {
  const count = Math.round(coverage(f) * 25);
  const t = enter(f, at(6) + 4);
  const bump =
    1 +
    0.12 *
      Math.max(
        0,
        ...[7, 9, 11, 13].map((b) => 1 - Math.abs(f - at(b) - 3) / 5),
      );
  return (
    <div
      style={{
        position: "absolute",
        left: 48,
        top: 1130,
        width: 330,
        padding: "26px 30px",
        rotate: "-4deg",
        scale: String(t),
        fontFamily,
        color: INK,
        ...sticker(PAPER, 44),
      }}
    >
      <div
        style={{
          fontWeight: 800,
          fontSize: 92,
          letterSpacing: -3,
          lineHeight: 1,
        }}
      >
        <span style={{ display: "inline-block", scale: String(bump) }}>
          {count}
        </span>
        <span style={{ fontSize: 48, color: "#5B4C8A" }}> / 25</span>
      </div>
      <div style={{ fontWeight: 800, fontSize: 32, marginTop: 6 }}>
        reels watched
      </div>
      <div
        style={{
          marginTop: 14,
          height: 30,
          borderRadius: 15,
          border: `5px solid ${INK}`,
          background: "#ECE6FF",
        }}
      >
        <div
          style={{
            width: `${(count / 25) * 100}%`,
            height: "100%",
            borderRadius: 10,
            background: YELLOW,
          }}
        />
      </div>
    </div>
  );
};

const Closed: React.FC<{ f: number }> = ({ f }) => {
  const loaf = enter(f, at(14) + 4, 12);
  const bubble = enter(f, at(15));
  return (
    <>
      <div
        style={{
          position: "absolute",
          left: 90,
          top: 440,
          width: 430,
          padding: "22px 0",
          textAlign: "center",
          fontFamily,
          fontWeight: 800,
          fontSize: 40,
          color: INK,
          scale: String(bubble),
          ...sticker(PAPER, 40, 0),
          border: `5px solid ${INK}`,
        }}
      >
        It&apos;s time to Clawse
      </div>
      <Img
        src={staticFile("brag/kitty_ginger_loaf.png")}
        style={{
          position: "absolute",
          left: SCREEN_W / 2 - 129,
          top: 660,
          width: 258,
          scale: String(loaf),
        }}
      />
      {[0, 1, 2].map((k) => {
        const p = ((f - at(15) + k * 12) % 36) / 36;
        return (
          <div
            key={k}
            style={{
              position: "absolute",
              left: 450 + p * 50,
              top: 650 - p * 120,
              fontFamily,
              fontWeight: 800,
              fontSize: 40 + k * 8,
              color: "#E8590C",
              opacity: f < at(15) ? 0 : Math.sin(Math.PI * p),
            }}
          >
            z
          </div>
        );
      })}
    </>
  );
};

const Clock: React.FC<{ f: number }> = ({ f }) => {
  const minute = 14 + SWIPES.filter((s) => f >= s).length;
  return (
    <div style={{ position: "absolute", left: 80, top: 560 }}>
      <Pop at={8}>
        <div
          style={{
            padding: "12px 30px",
            fontFamily,
            fontWeight: 800,
            fontSize: 46,
            color: INK,
            ...sticker(YELLOW, 40, 8),
          }}
        >
          2:{minute} AM
        </div>
      </Pop>
    </div>
  );
};

const PhoneAct: React.FC = () => {
  const f = useCurrentFrame();
  const pos = scrollPos(f);
  const first = Math.floor(pos);
  const drop = f >= at(6);
  const closed = f >= at(14);
  const punch = 1 + 0.035 * (1 - enter(f, at(6), 8, snap)) * (drop ? 1 : 0);
  const done = enter(f, at(14) + 5, 10);
  return (
    <AbsoluteFill style={{ background: closed ? YELLOW : drop ? BLUE : DOOM }}>
      {drop ? null : (
        <Headline
          text="Just one more reel."
          start={0}
          color={PAPER}
          size={124}
        />
      )}
      {drop ? null : <Clock f={f} />}
      {drop && !closed ? (
        <Headline
          tag="SCROLL LESS"
          text="Every scroll pulls the curtain down."
          start={at(6)}
          size={94}
        />
      ) : null}
      {closed ? (
        <Headline tag="ALL DONE" text="Then the show is over." start={at(14)} />
      ) : null}
      <div
        style={{
          position: "absolute",
          left: 234,
          top: 700,
          width: SCREEN_W,
          height: SCREEN_H,
          borderRadius: 78,
          overflow: "hidden",
          border: `16px solid ${INK}`,
          boxShadow: `22px 22px 0 ${INK}`,
          background: INK,
          rotate: "3deg",
          scale: String(punch),
        }}
      >
        {[first, first + 1].map((i) => (
          <div
            key={i}
            style={{ position: "absolute", left: 0, top: (i - pos) * SCREEN_H }}
          >
            <Reel i={i} />
          </div>
        ))}
        <Thumb f={f} />
        <Curtain f={f} />
        {closed ? <Closed f={f} /> : null}
      </div>
      {drop && !closed ? <LimitSticker f={f} /> : null}
      {closed ? (
        <div
          style={{
            position: "absolute",
            left: 48,
            top: 1290,
            padding: "24px 36px",
            rotate: "-4deg",
            scale: String(done),
            fontFamily,
            color: INK,
            ...sticker(MINT, 44),
          }}
        >
          <div
            style={{
              fontWeight: 800,
              fontSize: 88,
              letterSpacing: -3,
              lineHeight: 1,
            }}
          >
            25 / 25
          </div>
          <div style={{ fontWeight: 800, fontSize: 34, marginTop: 6 }}>
            100% covered
          </div>
        </div>
      ) : null}
    </AbsoluteFill>
  );
};

// ---------- scene 4: only the feeds ----------

const Chip: React.FC<{
  at: number;
  label: string;
  bg: string;
  mark: string;
  markBg: string;
}> = ({ at: start, label, bg, mark, markBg }) => (
  <Pop at={start}>
    <div
      style={{
        display: "flex",
        alignItems: "center",
        gap: 18,
        padding: "20px 30px 20px 20px",
        fontFamily,
        fontWeight: 800,
        fontSize: 44,
        color: INK,
        ...sticker(bg, 60, 8),
      }}
    >
      <div
        style={{
          width: 58,
          height: 58,
          borderRadius: "50%",
          background: markBg,
          border: `5px solid ${INK}`,
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
          fontSize: 34,
          color: PAPER,
        }}
      >
        {mark}
      </div>
      {label}
    </div>
  </Pop>
);

const GroupLabel: React.FC<{ at: number; text: string }> = ({
  at: start,
  text,
}) => (
  <Pop at={start}>
    <div
      style={{
        fontFamily,
        fontWeight: 800,
        fontSize: 36,
        letterSpacing: 4,
        color: INK,
        opacity: 0.75,
      }}
    >
      {text}
    </div>
  </Pop>
);

const Scoped: React.FC = () => {
  const s = at(20);
  const rel = (b: number) => at(b) - s;
  return (
    <AbsoluteFill style={{ background: MINT }}>
      <Headline
        tag="ONLY THE FEEDS"
        text="Reels & Shorts get the curtain."
        start={0}
        size={96}
      />
      <div
        style={{
          position: "absolute",
          left: 80,
          top: 700,
          width: 900,
          display: "flex",
          flexDirection: "column",
          gap: 26,
        }}
      >
        <GroupLabel at={rel(21)} text="CURTAIN DROPS ON" />
        <div style={{ display: "flex", gap: 24, flexWrap: "wrap" }}>
          <Chip
            at={rel(21.5)}
            label="Instagram Reels"
            bg={CREAM}
            mark="▼"
            markBg={WOOD}
          />
          <Chip
            at={rel(22)}
            label="YouTube Shorts"
            bg={CREAM}
            mark="▼"
            markBg={WOOD}
          />
        </div>
        <div style={{ height: 30 }} />
        <GroupLabel at={rel(23)} text="STAYS WIDE OPEN" />
        <div style={{ display: "flex", gap: 24, flexWrap: "wrap", width: 860 }}>
          {["Your DMs", "WhatsApp", "Chrome", "Notion"].map((l, i) => (
            <Chip
              key={l}
              at={rel(23.5 + i * 0.5)}
              label={l}
              bg={PAPER}
              mark="✓"
              markBg="#2B9A6B"
            />
          ))}
        </div>
      </div>
    </AbsoluteFill>
  );
};

// ---------- scene 5: pick your cat ----------

const CATS = [
  { file: "kitty_ginger_sticker", name: "Ginger", w: 155 },
  { file: "kitty_katrina_0", name: "Katrina", w: 125 },
  { file: "kitty_rolex_0", name: "Rolex", w: 218 },
  { file: "kitty_salmon_0", name: "Salmon", w: 142 },
  { file: "kitty_cypher_0", name: "Cypher", w: 117 },
  { file: "kitty_toni_sticker", name: "Toni", w: 190 },
];
const CAT_H = 360;
const BARS = [650, 1090];
const COLS = [190, 520, 850];

const Cats: React.FC = () => {
  const f = useCurrentFrame();
  const s = at(28);
  return (
    <AbsoluteFill style={{ background: LAVENDER }}>
      <Headline tag="COLLECT THEM" text="Pick your cat." start={0} size={110} />
      {BARS.map((y) => (
        <div
          key={y}
          style={{
            position: "absolute",
            left: 0,
            top: y,
            width: 1080,
            height: 22,
            background: WOOD,
            borderTop: `6px solid ${INK}`,
            borderBottom: `6px solid ${INK}`,
          }}
        />
      ))}
      {CATS.map((c, i) => {
        const start = at(28.5 + i * 0.5) - s;
        const t = enter(f, start, 12);
        const cx = COLS[i % 3];
        const top = BARS[Math.floor(i / 3)] + 4 - (1 - t) * 500;
        const swing =
          Math.sin((f - start) / 6) *
          7 *
          Math.exp(-Math.max(0, f - start) / 30);
        return (
          <React.Fragment key={c.file}>
            <Img
              src={staticFile(`brag/${c.file}.png`)}
              style={{
                position: "absolute",
                left: cx - c.w / 2,
                top,
                width: c.w,
                height: CAT_H,
                opacity: t > 0 ? 1 : 0,
                transformOrigin: "50% 0%",
                rotate: `${swing}deg`,
                imageRendering: "pixelated",
              }}
            />
            <div
              style={{
                position: "absolute",
                left: cx - 90,
                top: BARS[Math.floor(i / 3)] + CAT_H + 14,
                width: 180,
                textAlign: "center",
                fontFamily,
                fontWeight: 800,
                fontSize: 34,
                color: INK,
                opacity: enter(f, start + 6, 8),
              }}
            >
              {c.name}
            </div>
          </React.Fragment>
        );
      })}
    </AbsoluteFill>
  );
};

// ---------- scene 6: end card ----------

const EndCard: React.FC = () => {
  const f = useCurrentFrame();
  const icon = enter(f, 0, 12);
  return (
    <AbsoluteFill style={{ background: INK, alignItems: "center", fontFamily }}>
      <Img
        src={staticFile("brag/icon.png")}
        style={{
          position: "absolute",
          top: 380,
          width: 300,
          height: 300,
          borderRadius: 72,
          border: `6px solid ${PAPER}`,
          boxShadow: `16px 16px 0 ${YELLOW}`,
          scale: String(icon),
          rotate: `${(1 - icon) * -20}deg`,
        }}
      />
      <div
        style={{
          position: "absolute",
          top: 760,
          color: PAPER,
          fontWeight: 800,
          fontSize: 190,
          letterSpacing: -8,
          lineHeight: 1,
        }}
      >
        <Pop at={6}>Clawse</Pop>
      </div>
      <div
        style={{
          position: "absolute",
          top: 990,
          color: YELLOW,
          fontWeight: 800,
          fontSize: 70,
          letterSpacing: -2,
        }}
      >
        <Pop at={12}>Claw back your focus.</Pop>
      </div>
      <div style={{ position: "absolute", top: 1170 }}>
        <Pop at={18}>
          <div
            style={{
              padding: "22px 48px",
              fontWeight: 800,
              fontSize: 46,
              color: INK,
              ...sticker(PAPER, 60, 10),
              boxShadow: `10px 10px 0 ${YELLOW}`,
            }}
          >
            Now on Google Play
          </div>
        </Pop>
      </div>
    </AbsoluteFill>
  );
};

// A new scene slides up over the old one and lands exactly on its beat.
const SLIDE = 6;
const SlideIn: React.FC<{
  beat: number;
  until: number;
  bg: string;
  children: React.ReactNode;
}> = ({ beat, until, bg, children }) => {
  const from = at(beat) - SLIDE;
  return (
    <Sequence from={from} durationInFrames={at(until) - from}>
      <SlideWrap bg={bg}>{children}</SlideWrap>
    </Sequence>
  );
};
const SlideWrap: React.FC<{ bg: string; children: React.ReactNode }> = ({
  bg,
  children,
}) => {
  const f = useCurrentFrame();
  const y = interpolate(f, [0, SLIDE], [1920, 0], { ...clamp, easing: snap });
  return (
    <AbsoluteFill style={{ translate: `0px ${y}px`, background: bg }}>
      <Sequence from={SLIDE}>{children}</Sequence>
    </AbsoluteFill>
  );
};

const sfx = (name: string) => staticFile(`audio/${name}.wav`);

export const Brag: React.FC = () => (
  <AbsoluteFill style={{ background: INK }}>
    <Sequence durationInFrames={at(20)}>
      <PhoneAct />
    </Sequence>
    <SlideIn beat={20} until={28} bg={MINT}>
      <Scoped />
    </SlideIn>
    <SlideIn beat={28} until={34} bg={LAVENDER}>
      <Cats />
    </SlideIn>
    <SlideIn beat={34} until={40} bg={INK}>
      <EndCard />
    </SlideIn>

    <Audio name="Music" src={staticFile("audio/brag_music.wav")} volume={0.8} />
    {[1, 2, 3, 4, 5].map((b) => (
      <Audio
        key={`sw${b}`}
        name="Feed swipe"
        from={at(b) - 3}
        src={sfx("whoosh")}
        volume={0.1}
        playbackRate={1.6}
      />
    ))}
    <Audio
      name="Curtain arrives"
      from={at(6)}
      src={sfx("swish")}
      volume={0.45}
    />
    {[7, 9, 11, 13].map((b, i) => (
      <Audio
        key={`st${b}`}
        name="Curtain step"
        from={at(b)}
        src={sfx("swish")}
        volume={0.22}
        playbackRate={1.1 + i * 0.08}
      />
    ))}
    <Audio
      name="Curtain closes"
      from={at(14)}
      src={sfx("impact")}
      volume={0.5}
    />
    <Audio name="Loaf" from={at(14) + 4} src={sfx("peek")} volume={0.35} />
    {[20, 28, 34].map((b) => (
      <Audio
        key={`wh${b}`}
        name="Scene slide"
        from={at(b) - SLIDE - 2}
        src={sfx("whoosh")}
        volume={0.22}
      />
    ))}
    {[21.5, 22, 23.5, 24, 24.5, 25].map((b, i) => (
      <Audio
        key={`ch${b}`}
        name="Chip pop"
        from={at(b)}
        src={sfx("pop")}
        volume={0.2}
        playbackRate={1 + i * 0.06}
      />
    ))}
    {[28.5, 29, 29.5, 30, 30.5, 31].map((b, i) => (
      <Audio
        key={`cat${b}`}
        name="Cat drop"
        from={at(b)}
        src={sfx("pop")}
        volume={0.22}
        playbackRate={0.85 + i * 0.07}
      />
    ))}
    <Audio name="End chime" from={at(34)} src={sfx("chime")} volume={0.3} />
  </AbsoluteFill>
);
