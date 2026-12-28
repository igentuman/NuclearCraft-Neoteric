layout(std140) uniform BlackHoleConfig {
    vec4 CenterAndRadius;
    vec4 NormalAndAge;
    vec4 AxisAndTime;
    vec2 DepthToClip; // clip z = depth * x + y
};
