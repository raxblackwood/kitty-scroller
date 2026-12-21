import { Composition } from "remotion";
import { Brag } from "./Brag";
import { ClawsePromo } from "./ClawsePromo";

export const RemotionRoot: React.FC = () => {
  return (
    <>
      <Composition
        id="Brag"
        component={Brag}
        durationInFrames={600}
        fps={30}
        width={1080}
        height={1920}
      />
      <Composition
        id="ClawsePromo"
        component={ClawsePromo}
        durationInFrames={360}
        fps={30}
        width={1080}
        height={1920}
      />
    </>
  );
};
