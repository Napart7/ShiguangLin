"""Create two portable Blender VSE timelines from the finished short cuts."""
from pathlib import Path
import sys
import bpy

folder = Path(sys.argv[sys.argv.index('--') + 1]).resolve()
media = folder / 'Media'
tracks = folder / 'Tracks'
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.context.preferences.filepaths.save_version = 0


def movie(editor, name, file, channel, start, length):
    strip = editor.strips.new_movie(name, str(file), channel, start)
    assert abs(strip.fps - 60) < .01 and strip.content_duration == length, (name, strip.fps, strip.content_duration)
    strip.blend_type = 'ALPHA_OVER'
    strip.filepath = '//Media/' + file.name
    strip.select = False
    return strip


def timeline(scene, version):
    scene.name = version + ('  我就刷5分钟' if version == 'A' else '  你再划一下试试')
    scene.frame_start, scene.frame_end = 1, 792
    scene.view_settings.view_transform = 'Standard'
    scene.view_settings.look = 'None'
    r = scene.render
    r.fps, r.fps_base = 60, 1.0
    r.resolution_x, r.resolution_y, r.resolution_percentage = 1080, 1920, 100
    r.use_sequencer = True
    r.image_settings.media_type = 'VIDEO'
    r.image_settings.file_format = 'FFMPEG'
    r.ffmpeg.format, r.ffmpeg.codec, r.ffmpeg.audio_codec = 'MPEG4', 'H264', 'AAC'
    r.ffmpeg.audio_mixrate, r.ffmpeg.audio_bitrate = 48000, 224
    r.ffmpeg.constant_rate_factor = 'CUSTOM'
    r.ffmpeg.custom_constant_rate_factor = 15
    r.filepath = '//' + version + '-export.mp4'
    scene.sync_mode = 'AUDIO_SYNC'
    editor = scene.sequence_editor_create()
    for channel, (name, file) in enumerate([
            ('混音', version+'-mix.wav'), ('旁白', version+'-voice.wav'),
            ('音效', version+'-effects.wav'), ('配乐', 'music.wav')], 1):
        st = editor.strips.new_sound(name, str(tracks/file), channel, 1)
        st.sound.filepath = '//Tracks/' + file
        st.show_waveform = True
        st.select = False
        st.mute = channel != 1
        assert st.content_duration == 792
    movie(editor, '开场底片', media/(version+'-base.mp4'), 5, 1, 180)
    movie(editor, '时钟和字幕', media/(version+'-type.mov'), 6, 1, 180)
    movie(editor, '严格模式与云鲸树', media/'body.mp4', 5, 181, 612)
    for fr, title in [(1,'深夜'), (100 if version=='A' else 73,'早上'),(181,'第二晚'),
                      (289,'拦截'), (427,'倒计时'), (505,'云鲸树'), (613,'四季林地')]:
        scene.timeline_markers.new(title,frame=fr)
    for index, name in enumerate(['混音','旁白','音效','音乐','画面','开场文字'],1):
        editor.channels[index].name = name
    scene.frame_set(1)


first = bpy.context.scene
timeline(first,'B')
timeline(bpy.data.scenes.new('A'),'A')
window = bpy.context.window
if window and bpy.data.workspaces.get('Video Editing'):
    window.workspace = bpy.data.workspaces['Video Editing']
if window:
    window.scene = first
file = folder / 'ShiguangLin-v2.blend'
bpy.ops.wm.save_as_mainfile(filepath=str(file), relative_remap=False, compress=True)
bpy.ops.wm.open_mainfile(filepath=str(file))
for scene in list(bpy.data.scenes):
    bpy.context.window.scene = scene
    assert bpy.context.scene == scene
    assert len(scene.sequence_editor.strips) == 7
    for strip in scene.sequence_editor.strips:
        p = strip.sound.filepath if strip.type == 'SOUND' else strip.filepath
        assert p.startswith('//') and Path(bpy.path.abspath(p)).is_file(), p
    r = scene.render
    r.resolution_percentage=25
    r.image_settings.media_type='IMAGE'
    r.image_settings.file_format='PNG'
    for frame in (1, 80, 134, 181, 390, 792):
        scene.frame_set(frame)
        r.filepath = str(folder.parent / ('test-'+scene.name[0]+'-'+str(frame)+'.png'))
        bpy.ops.render.render(write_still=True)
print('PORTABLE_TIMELINES_VALIDATED')
