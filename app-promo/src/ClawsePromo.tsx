import { loadFont } from "@remotion/google-fonts/BricolageGrotesque";
import { Audio } from "@remotion/media";
import React from "react";
import {
  AbsoluteFill,
  Easing,
  interpolate,
  Sequence,
  staticFile,
  useCurrentFrame,
} from "remotion";

const { fontFamily } = loadFont("normal", {
  weights: ["500", "800"],
  subsets: ["latin"],
});

// Sticker palette, same values as app/src/main/res/values/colors.xml
const INK = "#1A1325";
const PAPER = "#FFFCF5";
const LAVENDER = "#EFE9FF";
const YELLOW = "#FFD43B";
const BLUE = "#8EC5FF";
const PINK = "#FF9AC9";
const MINT = "#5FD9A6";
const FUR = "#FFA726";
const CARD_COLORS = [BLUE, PINK, YELLOW, MINT];

const clamp = { extrapolateLeft: "clamp", extrapolateRight: "clamp" } as const;
const pop = Easing.spring({ damping: 11 });
const snap = Easing.bezier(0.16, 1, 0.3, 1);

// 0 -> 1 progress of an entrance that starts at `start` and lasts `dur` frames.
const enter = (frame: number, start: number, dur = 12, easing = pop) =>
  interpolate(frame, [start, start + dur], [0, 1], { ...clamp, easing });

const sticker = (background: string, radius = 44): React.CSSProperties => ({
  background,
  border: `7px solid ${INK}`,
  borderRadius: radius,
  boxShadow: `14px 14px 0 ${INK}`,
});

const headline: React.CSSProperties = {
  fontFamily,
  fontWeight: 800,
  color: INK,
  letterSpacing: -5,
  lineHeight: 0.95,
};

// A word that springs up into place.
const Pop: React.FC<{
  at: number;
  children: React.ReactNode;
  style?: React.CSSProperties;
}> = ({ at, children, style }) => {
  const t = enter(useCurrentFrame(), at, 10);
  return (
    <span
      style={{
        display: "inline-block",
        opacity: t > 0 ? 1 : 0,
        scale: String(0.4 + 0.6 * t),
        translate: `0px ${(1 - t) * 80}px`,
        ...style,
      }}
    >
      {children}
    </span>
  );
};

const Heart = () => (
  <svg width={54} height={54} viewBox="0 0 24 24">
    <path
      d="M12 21s-7.5-4.6-10-9.3C.4 8.4 2.3 4 6.4 4c2.4 0 4 1.4 5.6 3.4C13.6 5.4 15.2 4 17.6 4c4.1 0 6 4.4 4.4 7.7C19.5 16.4 12 21 12 21z"
      fill={PINK}
      stroke={INK}
      strokeWidth={2.2}
      strokeLinejoin="round"
    />
  </svg>
);

const ReelCard: React.FC<{
  color: string;
  views: string;
  style?: React.CSSProperties;
}> = ({ color, views, style }) => (
  <div
    style={{
      position: "absolute",
      left: 240,
      width: 600,
      height: 860,
      overflow: "hidden",
      ...sticker(color),
      ...style,
    }}
  >
    <div
      style={{
        position: "absolute",
        top: 40,
        left: 40,
        display: "flex",
        gap: 20,
        alignItems: "center",
      }}
    >
      <div
        style={{
          width: 76,
          height: 76,
          borderRadius: "50%",
          background: PAPER,
          border: `7px solid ${INK}`,
        }}
      />
      <div>
        <div style={{ width: 220, height: 22, borderRadius: 11, background: INK }} />
        <div
          style={{
            width: 140,
            height: 22,
            borderRadius: 11,
            background: INK,
            opacity: 0.3,
            marginTop: 14,
          }}
        />
      </div>
    </div>
    <div
      style={{
        position: "absolute",
        left: 210,
        top: 340,
        width: 180,
        height: 180,
        borderRadius: "50%",
        background: PAPER,
        border: `7px solid ${INK}`,
        boxShadow: `8px 8px 0 ${INK}`,
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
      }}
    >
      <svg width={70} height={80} viewBox="0 0 70 80" style={{ marginLeft: 12 }}>
        <path
          d="M10 6 L64 40 L10 74 Z"
          fill={INK}
          stroke={INK}
          strokeWidth={8}
          strokeLinejoin="round"
        />
      </svg>
    </div>
    <div
      style={{
        position: "absolute",
        left: 40,
        right: 40,
        bottom: 40,
        display: "flex",
        alignItems: "center",
        justifyContent: "space-between",
      }}
    >
      <div
        style={{
          display: "flex",
          alignItems: "center",
          gap: 12,
          fontFamily,
          fontWeight: 800,
          fontSize: 46,
          color: INK,
        }}
      >
        <Heart />
        {views}
      </div>
      <div
        style={{
          width: 200,
          height: 24,
          borderRadius: 12,
          border: `6px solid ${INK}`,
          background: PAPER,
          overflow: "hidden",
        }}
      >
        <div style={{ width: "62%", height: "100%", background: INK }} />
      </div>
    </div>
  </div>
);

// The Clawse kitty. `eyes` squashes the eyes for a blink (1 = open).
const Cat: React.FC<{ size: number; eyes?: number }> = ({ size, eyes = 1 }) => (
  <svg width={size} height={size * 0.9} viewBox="0 0 400 360">
    <g stroke={INK} strokeWidth={12} strokeLinejoin="round" strokeLinecap="round">
      <path d="M62 170 L92 26 L182 98 Z" fill={FUR} />
      <path d="M338 170 L308 26 L218 98 Z" fill={FUR} />
      <path d="M96 128 L108 66 L150 100 Z" fill={PINK} strokeWidth={0} />
      <path d="M304 128 L292 66 L250 100 Z" fill={PINK} strokeWidth={0} />
      <ellipse cx={200} cy={205} rx={168} ry={140} fill={FUR} />
      <ellipse cx={112} cy={248} rx={24} ry={15} fill={PINK} strokeWidth={0} />
      <ellipse cx={288} cy={248} rx={24} ry={15} fill={PINK} strokeWidth={0} />
      <ellipse cx={145} cy={200} rx={22} ry={24 * eyes} fill={INK} strokeWidth={0} />
      <ellipse cx={255} cy={200} rx={22} ry={24 * eyes} fill={INK} strokeWidth={0} />
      {eyes > 0.6 ? (
        <>
          <circle cx={152} cy={190} r={7} fill={PAPER} strokeWidth={0} />
          <circle cx={262} cy={190} r={7} fill={PAPER} strokeWidth={0} />
        </>
      ) : null}
      <path d="M187 232 L213 232 L200 246 Z" fill={PINK} strokeWidth={6} />
      <path d="M200 246 Q192 266 176 258 M200 246 Q208 266 224 258" fill="none" strokeWidth={8} />
      <path
        d="M40 222 L96 232 M44 262 L98 254 M360 222 L304 232 M356 262 L302 254"
        fill="none"
        strokeWidth={7}
      />
    </g>
  </svg>
);

const Paw: React.FC<{ style?: React.CSSProperties }> = ({ style }) => (
  <svg width={150} height={110} viewBox="0 0 150 110" style={{ position: "absolute", ...style }}>
    <g stroke={INK} strokeWidth={10} strokeLinecap="round">
      <ellipse cx={75} cy={55} rx={66} ry={46} fill={FUR} />
      <path d="M55 70 L55 96 M95 70 L95 96" fill="none" />
    </g>
  </svg>
);

// Scene 1: reels stack up in layers, the counter climbs.
const Feed = () => {
  const frame = useCurrentFrame();
  const rotations = [-6, 5, -3, 7, -5, 3, -7, 4, -2];
  const views = ["1.2M", "88K", "4.1M", "530K", "2.7M", "19K", "9.9M", "640K", "3.3M"];
  const watched = Math.round(
    interpolate(frame, [0, 88], [1, 312], { ...clamp, easing: Easing.in(Easing.cubic) }),
  );
  return (
    <AbsoluteFill style={{ background: LAVENDER }}>
      {rotations.map((rot, i) => {
        const start = i * 8;
        const t = enter(frame, start, 14);
        const depth = interpolate(frame, [start + 8, start + 56], [0, 6], clamp);
        return (
          <ReelCard
            key={i}
            color={CARD_COLORS[i % 4]}
            views={views[i]}
            style={{
              top: 560,
              opacity: frame >= start ? 1 : 0,
              translate: `0px ${(1 - t) * 1500 - depth * 30}px`,
              rotate: `${rot * t}deg`,
              scale: String(1 - depth * 0.035),
            }}
          />
        );
      })}
      <div style={{ position: "absolute", top: 130, left: 90, right: 90, fontSize: 150, ...headline }}>
        <Pop at={4}>Just</Pop> <Pop at={8}>one</Pop>
        <br />
        <Pop at={12}>more</Pop>{" "}
        <Pop at={16} style={{ ...sticker(YELLOW, 30), padding: "0 24px", rotate: "-3deg" }}>
          reel.
        </Pop>
      </div>
      <div
        style={{
          position: "absolute",
          bottom: 120,
          left: 0,
          right: 0,
          textAlign: "center",
          fontFamily,
          color: INK,
        }}
      >
        <div style={{ fontSize: 40, fontWeight: 500, letterSpacing: 8 }}>REELS WATCHED</div>
        <div style={{ fontSize: 150, fontWeight: 800, letterSpacing: -4, lineHeight: 1 }}>
          {String(watched).padStart(3, "0")}
        </div>
      </div>
    </AbsoluteFill>
  );
};

// Scene 2: the feed turns into a blur, the punchline slams in.
const Spiral = () => {
  const frame = useCurrentFrame();
  const scroll = interpolate(frame, [0, 60], [0, 9000], { ...clamp, easing: Easing.in(Easing.quad) });
  const slam = enter(frame, 6, 8, snap);
  return (
    <AbsoluteFill style={{ background: INK }}>
      <AbsoluteFill
        style={{
          opacity: 0.55,
          filter: `blur(${interpolate(frame, [0, 40], [1, 10], clamp)}px)`,
        }}
      >
        {Array.from({ length: 14 }, (_, i) => (
          <ReelCard
            key={i}
            color={CARD_COLORS[i % 4]}
            views="∞"
            style={{ top: 200 + i * 960 - scroll, rotate: `${i % 2 ? 3 : -3}deg` }}
          />
        ))}
      </AbsoluteFill>
      <div
        style={{
          position: "absolute",
          top: 640,
          left: 0,
          right: 0,
          textAlign: "center",
          ...headline,
          color: PAPER,
          fontSize: 230,
          opacity: frame >= 6 ? 1 : 0,
          scale: String(2.6 - 1.6 * slam),
        }}
      >
        3 hours.
      </div>
      <div style={{ position: "absolute", top: 940, left: 0, right: 0, textAlign: "center" }}>
        <Pop
          at={22}
          style={{
            ...headline,
            ...sticker(YELLOW, 36),
            fontSize: 200,
            padding: "0 50px 20px",
            rotate: "-5deg",
            boxShadow: `16px 16px 0 ${PINK}`,
          }}
        >
          gone.
        </Pop>
      </div>
    </AbsoluteFill>
  );
};

// Scene 3: the curtain drops and the kitty peeks out.
const Curtain = () => {
  const frame = useCurrentFrame();
  const drop = enter(frame, 0, 18);
  const peek = enter(frame, 14, 14);
  const folds = [90, 270, 450, 630, 810, 990];
  const scallops = Array.from({ length: 12 }, (_, i) => `A45 45 0 0 1 ${1080 - (i + 1) * 90} 1200`).join(" ");
  return (
    <AbsoluteFill style={{ background: PAPER }}>
      <div
        style={{
          position: "absolute",
          left: 260,
          top: 820,
          opacity: frame >= 14 ? 1 : 0,
          translate: `0px ${peek * 230}px`,
          rotate: `${interpolate(frame, [28, 40, 52], [0, -6, 0], clamp)}deg`,
        }}
      >
        <Cat size={560} eyes={interpolate(frame, [56, 59, 62], [1, 0.1, 1], clamp)} />
      </div>
      <svg
        width={1080}
        height={1300}
        viewBox="0 0 1080 1300"
        style={{ position: "absolute", top: 0, translate: `0px ${(drop - 1) * 1350}px` }}
      >
        <path
          d={`M-20 -20 H1100 V1200 H1080 ${scallops} H-20 Z`}
          fill={PINK}
          stroke={INK}
          strokeWidth={8}
        />
        {folds.map((x) => (
          <path key={x} d={`M${x} 40 V1180`} stroke="#F27BB4" strokeWidth={14} strokeLinecap="round" />
        ))}
        <rect x={-10} y={0} width={1100} height={44} fill={INK} />
      </svg>
      <Paw style={{ left: 150, top: 1175, opacity: frame >= 22 ? 1 : 0, scale: String(enter(frame, 22, 10)) }} />
      <Paw style={{ left: 780, top: 1175, opacity: frame >= 25 ? 1 : 0, scale: String(enter(frame, 25, 10)) }} />
      <div style={{ position: "absolute", top: 1560, left: 0, right: 0, textAlign: "center" }}>
        <div style={{ ...headline, fontSize: 140 }}>
          <Pop at={26}>Meet</Pop> <Pop at={30} style={{ color: "#E2408F" }}>Clawse.</Pop>
        </div>
        <div style={{ fontFamily, fontWeight: 500, fontSize: 50, color: INK, marginTop: 24 }}>
          <Pop at={38}>The kitty that curtains your doomscroll.</Pop>
        </div>
      </div>
    </AbsoluteFill>
  );
};

// Scene 4: supported feeds stack in like browser tabs.
const Platforms = () => {
  const frame = useCurrentFrame();
  const tabs = [
    { label: "Instagram Reels", color: PINK },
    { label: "YouTube Shorts", color: YELLOW },
    { label: "Snapchat Spotlight", color: BLUE },
    { label: "Facebook Reels", color: MINT },
  ];
  return (
    <AbsoluteFill style={{ background: LAVENDER }}>
      <div style={{ position: "absolute", top: 190, left: 90, right: 90, fontSize: 150, ...headline }}>
        <Pop at={4}>Only</Pop> <Pop at={7}>the</Pop> <Pop at={10}>feed.</Pop>
      </div>
      {tabs.map(({ label, color }, i) => {
        const t = enter(frame, 10 + i * 6, 12);
        const side = i % 2 ? 1 : -1;
        return (
          <div
            key={label}
            style={{
              position: "absolute",
              left: 110,
              top: 560 + i * 220,
              width: 860,
              height: 170,
              ...sticker(color, 40),
              display: "flex",
              alignItems: "center",
              padding: "0 40px",
              gap: 30,
              boxSizing: "border-box",
              translate: `${(1 - t) * side * 1300}px 0px`,
              rotate: `${side * -2 * t}deg`,
            }}
          >
            <div style={{ fontFamily, fontWeight: 800, fontSize: 58, color: INK, flex: 1, letterSpacing: -1 }}>
              {label}
            </div>
            <svg
              width={86}
              height={86}
              viewBox="0 0 86 86"
              style={{ scale: String(enter(frame, 22 + i * 6, 10)) }}
            >
              <circle cx={43} cy={43} r={36} fill={INK} />
              <path
                d="M26 44 L38 56 L61 31"
                fill="none"
                stroke={PAPER}
                strokeWidth={10}
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          </div>
        );
      })}
      <div
        style={{
          position: "absolute",
          top: 1500,
          left: 0,
          right: 0,
          textAlign: "center",
          fontFamily,
          fontWeight: 500,
          fontSize: 66,
          color: INK,
        }}
      >
        <Pop at={40}>
          Never your{" "}
          <span style={{ fontWeight: 800, textDecoration: "underline", textDecorationThickness: 8 }}>
            whole phone.
          </span>
        </Pop>
      </div>
    </AbsoluteFill>
  );
};

// Scene 5: logo end card.
const EndCard = () => {
  const frame = useCurrentFrame();
  const cat = enter(frame, 0, 14);
  return (
    <AbsoluteFill style={{ background: YELLOW, alignItems: "center" }}>
      <div
        style={{
          position: "absolute",
          top: 330,
          scale: String(cat),
          rotate: `${(1 - cat) * -20}deg`,
        }}
      >
        <Cat size={620} eyes={interpolate(frame, [30, 33, 36], [1, 0.1, 1], clamp)} />
      </div>
      <div style={{ position: "absolute", top: 930, ...headline, fontSize: 250, letterSpacing: -10 }}>
        {"Clawse".split("").map((ch, i) => (
          <Pop key={i} at={6 + i * 2}>
            {ch}
          </Pop>
        ))}
      </div>
      <div style={{ position: "absolute", top: 1230, fontFamily, fontWeight: 500, fontSize: 64, color: INK }}>
        <Pop at={20}>Claw back your time.</Pop>
      </div>
      <div style={{ position: "absolute", top: 1420 }}>
        <Pop
          at={26}
          style={{
            ...sticker(INK, 999),
            boxShadow: `12px 12px 0 ${PINK}`,
            color: PAPER,
            fontFamily,
            fontWeight: 800,
            fontSize: 52,
            padding: "26px 60px",
          }}
        >
          On Google Play
        </Pop>
      </div>
    </AbsoluteFill>
  );
};

// Three layered panels sweep across a cut. The cut sits at local frame 12, when the top panel covers the screen.
const Wipe: React.FC<{ colors: string[]; horizontal?: boolean }> = ({ colors, horizontal }) => {
  const frame = useCurrentFrame();
  return (
    <AbsoluteFill style={{ overflow: "hidden" }}>
      {colors.map((color, k) => {
        const inT = interpolate(frame, [k * 2, k * 2 + 8], [-1, 0], { ...clamp, easing: snap });
        const outT = interpolate(frame, [14 + (2 - k) * 2, 22 + (2 - k) * 2], [0, 1], {
          ...clamp,
          easing: Easing.in(Easing.cubic),
        });
        const offset = (inT + outT) * 110;
        return (
          <div
            key={color}
            style={{
              position: "absolute",
              inset: horizontal ? "0 -100px 0 -100px" : "-100px 0 -100px 0",
              background: color,
              border: `8px solid ${INK}`,
              borderRadius: 80,
              translate: horizontal ? `${-offset}% 0%` : `0% ${offset}%`,
            }}
          />
        );
      })}
    </AbsoluteFill>
  );
};

export const ClawsePromo = () => (
  <AbsoluteFill style={{ background: LAVENDER }}>
    <Sequence name="Feed" durationInFrames={90}>
      <Feed />
    </Sequence>
    <Sequence name="Spiral" from={90} durationInFrames={60}>
      <Spiral />
    </Sequence>
    <Sequence name="Curtain" from={150} durationInFrames={90}>
      <Curtain />
    </Sequence>
    <Sequence name="Platforms" from={240} durationInFrames={75}>
      <Platforms />
    </Sequence>
    <Sequence name="End card" from={315} durationInFrames={45}>
      <EndCard />
    </Sequence>
    <Sequence name="Wipe to curtain" from={138} durationInFrames={30}>
      <Wipe colors={[YELLOW, BLUE, MINT]} />
    </Sequence>
    <Sequence name="Wipe to platforms" from={228} durationInFrames={30}>
      <Wipe colors={[PINK, YELLOW, PAPER]} horizontal />
    </Sequence>
    <Sequence name="Wipe to end card" from={303} durationInFrames={30}>
      <Wipe colors={[MINT, BLUE, PINK]} />
    </Sequence>

    {/* Sound. All files come from scripts/make_audio.py; the music is 120 BPM so every cut lands on a beat. */}
    <Audio name="Music" src={staticFile("audio/music.wav")} volume={0.65} />
    {[0, 8, 16, 24, 32, 40, 48, 56, 64].map((at, i) => (
      <Audio key={at} name="Card pop" from={at} src={staticFile("audio/pop.wav")} volume={0.35} playbackRate={0.9 + i * 0.06} />
    ))}
    <Audio name="Into the spiral" from={84} src={staticFile("audio/whoosh.wav")} volume={0.6} />
    <Audio name="3 hours slam" from={97} src={staticFile("audio/impact.wav")} volume={0.9} />
    <Audio name="Gone pop" from={112} src={staticFile("audio/pop.wav")} volume={0.6} playbackRate={0.75} />
    <Audio name="Wipe whoosh 1" from={138} src={staticFile("audio/whoosh.wav")} volume={0.5} />
    <Audio name="Curtain drop" from={148} src={staticFile("audio/swish.wav")} volume={0.7} />
    <Audio name="Kitty peek" from={164} src={staticFile("audio/peek.wav")} volume={0.55} />
    <Audio name="Paw left" from={172} src={staticFile("audio/tick.wav")} volume={0.4} />
    <Audio name="Paw right" from={175} src={staticFile("audio/tick.wav")} volume={0.4} />
    <Audio name="Wipe whoosh 2" from={228} src={staticFile("audio/whoosh.wav")} volume={0.5} />
    {[250, 256, 262, 268].map((at, i) => (
      <Audio key={at} name="Tab pop" from={at} src={staticFile("audio/pop.wav")} volume={0.45} playbackRate={1 + i * 0.12} />
    ))}
    {[262, 268, 274, 280].map((at) => (
      <Audio key={at} name="Check tick" from={at} src={staticFile("audio/tick.wav")} volume={0.45} />
    ))}
    <Audio name="Wipe whoosh 3" from={303} src={staticFile("audio/whoosh.wav")} volume={0.5} />
    <Audio name="End kitty" from={315} src={staticFile("audio/peek.wav")} volume={0.55} />
    <Audio name="Tagline chime" from={335} src={staticFile("audio/chime.wav")} volume={0.4} />
    <Audio name="Button click" from={341} src={staticFile("audio/tick.wav")} volume={0.5} />
  </AbsoluteFill>
);
