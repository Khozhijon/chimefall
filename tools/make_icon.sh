#!/bin/zsh
# Draws the launcher icon with ImageMagick: three chime bars and the glass marble on walnut.
# PICO shows two layers (disc behind, bars in front) and wants a soft inner-edge mask for each.
set -e
cd "${0:A:h:h}/app/src/main/res"
T=$(mktemp -d "${TMPDIR:-/tmp}/icon.XXXXXX")

magick -size 1024x1024 radial-gradient:'#5a3a29'-'#1d110b' \
  \( -size 1024x1024 xc:black -fill white -draw "circle 512,512 512,10" \) \
  -alpha off -compose CopyOpacity -composite PNG32:drawable/icon_3d_layer_0.png

args=()
for spec in "227 424 513 516 #d2483f" "512 658 798 566 #31b7aa" "242 702 528 794 #e39a3a"; do
  s=(${=spec})
  args+=(-fill none -stroke "$s[5]" -strokewidth 74 -draw "line $s[1],$s[2] $s[3],$s[4]"
         -stroke none -fill '#e9c26a'
         -draw "circle $s[1],$s[2] $s[1],$(($s[2] - 44))" -draw "circle $s[3],$s[4] $s[3],$(($s[4] - 44))"
         -fill '#fff0c2'
         -draw "circle $(($s[1] - 12)),$(($s[2] - 14)) $(($s[1] - 12)),$(($s[2] - 24))"
         -draw "circle $(($s[3] - 12)),$(($s[4] - 14)) $(($s[3] - 12)),$(($s[4] - 24))")
done
args+=(-stroke none -fill '#9fc4ff' -draw "circle 404,378 404,366" -draw "circle 452,328 452,313" -draw "circle 515,300 515,282")

magick -size 1024x1024 xc:none "${args[@]}" \
  \( -size 190x190 radial-gradient:'#ffffff'-'#6f9dff' \
     \( -size 190x190 xc:black -fill white -draw "circle 95,95 95,1" \) -alpha off -compose CopyOpacity -composite \) \
  -geometry +545+225 -compose over -composite \
  -fill white -stroke none -draw "circle 608,288 608,268" \
  PNG32:drawable/icon_3d_layer_1.png

for i in 0 1; do
  magick drawable/icon_3d_layer_$i.png -alpha extract -threshold 50% -morphology Distance Euclidean:7,100 \
    -level 0.5%,4.0% $T/mask.png
  magick $T/mask.png $T/mask.png -alpha off -compose CopyOpacity -composite PNG32:drawable/icon_3d_sdf_$i.png
done

magick drawable/icon_3d_layer_0.png drawable/icon_3d_layer_1.png -compose over -composite PNG32:mipmap-xxxhdpi/ic_spatial_launcher.png
magick drawable/icon_3d_layer_1.png -background none -gravity center -extent 1424x1424 PNG32:drawable/ic_launcher_foreground.png
rm -rf $T
echo ICON_DONE
