import { Composition } from "remotion";
import { ClawsePromo } from "./ClawsePromo";

export const RemotionRoot: React.FC = () => {
  return (
    <Composition
      id="ClawsePromo"
      component={ClawsePromo}
      durationInFrames={360}
      fps={30}
      width={1080}
      height={1920}
    />
  );
};
