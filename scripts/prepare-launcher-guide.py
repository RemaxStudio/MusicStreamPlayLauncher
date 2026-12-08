"""Normalize checked-in product originals for Launcher Guide 0.1.1-debug01 (Pillow)."""
from pathlib import Path
import hashlib
import json
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parents[1] / 'app/launcher-guide'
SPECS = [
    ('guide1_bg',1125,2436,200,'190:3123'),
    ('guide_title',827,310,100,'190:3132'),
    ('guide_hand',187,217,50,'190:3137'),
    ('guide_loading_bg',1122,2436,200,'190:3038'),
    ('guide_loading_icon',306,306,50,'190:3045'),
    ('guide2_bg',1125,2436,200,'190:3140'),
    ('guide2_phone',366,366,50,'190:3191'),
    ('guide_popup_illustration',302,275,50,'190:3114'),
    ('guide_legacy_bg',1080,2376,200,'novi_guide_game_bg.png'),
    ('guide_legacy_character',354,354,50,'novi_guide2_image.png'),
    ('guide_legacy_phone',868,1211,100,'novi_guide2_image2.png'),
    ('guide_legacy_row_selected',750,126,30,'novi_b_guide_game_cell_bg_def.png'),
    ('guide_legacy_row_other',875,146,30,'novi_guide_game_cell_bg_other.png'),
    ('guide_legacy_home_screen',744,818,100,'novi_guide4_image_page4.png'),
    ('guide_legacy_ic_home_app',236,236,50,'novi_icon_homeapp.png'),
    ('guide_legacy_btn_main',497,176,30,'novi_btn_main_bg.9.png'),
    ('guide_legacy_btn_sec',497,176,30,'novi_btn_sec_bg.9.png'),
]

def main():
    output = ROOT / 'images'
    output.mkdir(exist_ok=True)
    records = []
    for name,w,h,kb,source in SPECS:
        original = ROOT / 'originals' / ('legacy/'+source if name.startswith('guide_legacy') else 'figma/'+name+'.png')
        im = Image.open(original).convert('RGBA')
        original_size = im.size
        if 'btn_' in name:
            im = im.crop((1,1,im.width-1,im.height-1))
            method = 'crop 1px nine-patch markers'
        elif name.endswith('_bg'):
            im = ImageOps.fit(im,(w,h),Image.Resampling.LANCZOS)
            # Product Figma canvas (新版设桌页) uses #FFFFFF behind the group.
            im = Image.alpha_composite(Image.new('RGBA',(w,h),'#FFFFFF'),im)
            method = 'center crop, preserve aspect ratio, flatten on Figma canvas #FFFFFF'
        else:
            scaled = ImageOps.contain(im,(w,h),Image.Resampling.LANCZOS)
            im = Image.new('RGBA',(w,h))
            im.alpha_composite(scaled,((w-scaled.width)//2,(h-scaled.height)//2))
            method = 'contain, preserve aspect ratio, transparent padding'
        assert im.size == (w,h), (name, im.size)
        dest = output / (name + ('.png' if 'btn_' in name else '.webp'))
        if dest.suffix == '.png':
            im.save(dest,optimize=True)
        else:
            for quality in (92,88,84,80,76,72,68):
                im.save(dest,quality=quality,method=6)
                if dest.stat().st_size <= kb*1024: break
        assert dest.stat().st_size <= kb*1024, (name,dest.stat().st_size)
        records.append(dict(name=name,source=source,original=str(original.relative_to(ROOT)),
            original_size=original_size,original_sha256=hashlib.sha256(original.read_bytes()).hexdigest(),
            output=str(dest.relative_to(ROOT)),size=[w,h],bytes=dest.stat().st_size,method=method))
    (ROOT/'asset-manifest.json').write_text(json.dumps({'figma_file':'lkBu5TkmjDKM97E5K0yX4j','product_node':'190:3034','assets':records},ensure_ascii=False,indent=2)+'\n')
    print(f'Validated {len(records)} product assets.')

if __name__ == '__main__': main()
