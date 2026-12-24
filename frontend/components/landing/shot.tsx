import Image, { type StaticImageData } from "next/image";
import { cn } from "@/lib/utils";

/** A real screen of the app in a plain frame. Captured by scripts/screenshots.mjs. */
export function Shot({
  src,
  alt,
  sizes,
  priority,
  className,
}: {
  src: StaticImageData;
  alt: string;
  sizes: string;
  priority?: boolean;
  className?: string;
}) {
  return (
    <div className={cn("glass rounded-lg p-1.5 sm:p-2", className)}>
      <Image src={src} alt={alt} sizes={sizes} priority={priority} className="h-auto w-full rounded-md" />
    </div>
  );
}

export function PhoneShot({ src, alt, className }: { src: StaticImageData; alt: string; className?: string }) {
  return (
    <div className={cn("glass mx-auto max-w-[17rem] rounded-lg p-1.5", className)}>
      <Image src={src} alt={alt} sizes="272px" className="h-auto w-full rounded-md" />
    </div>
  );
}
